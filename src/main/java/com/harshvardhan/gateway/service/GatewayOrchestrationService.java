package com.harshvardhan.gateway.service;

import com.harshvardhan.gateway.audit.AuditDecision;
import com.harshvardhan.gateway.audit.AuditEvent;
import com.harshvardhan.gateway.audit.AuditProducer;
import com.harshvardhan.gateway.auth.AuthPrincipal;
import com.harshvardhan.gateway.cache.CachedEntry;
import com.harshvardhan.gateway.cache.SemanticCacheService;
import com.harshvardhan.gateway.dto.ChatRequest;
import com.harshvardhan.gateway.dto.ChatResponse;
import com.harshvardhan.gateway.exception.GatewayExceptions.GuardrailViolationException;
import com.harshvardhan.gateway.exception.GatewayExceptions.PolicyViolationException;
import com.harshvardhan.gateway.guardrails.GuardrailResult;
import com.harshvardhan.gateway.guardrails.input.PiiDetector;
import com.harshvardhan.gateway.guardrails.input.PromptInjectionDetector;
import com.harshvardhan.gateway.guardrails.input.TokenCapValidator;
import com.harshvardhan.gateway.guardrails.output.OutputSchemaValidator;
import com.harshvardhan.gateway.guardrails.output.UnsafeContentScanner;
import com.harshvardhan.gateway.metrics.GatewayMetrics;
import com.harshvardhan.gateway.policy.PolicyDecision;
import com.harshvardhan.gateway.policy.PolicyEngine;
import com.harshvardhan.gateway.routing.ModelResponse;
import com.harshvardhan.gateway.routing.ModelRouter;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * The pipeline described in the spec's architecture diagram, in order:
 * policy -> input guardrails -> semantic cache -> model router -> output
 * guardrails -> async audit publish. Auth and rate limiting already happened
 * in the filter chain by the time a request reaches here.
 */
@Service
public class GatewayOrchestrationService {

    private final PolicyEngine policyEngine;
    private final PromptInjectionDetector promptInjectionDetector;
    private final PiiDetector piiDetector;
    private final TokenCapValidator tokenCapValidator;
    private final OutputSchemaValidator outputSchemaValidator;
    private final UnsafeContentScanner unsafeContentScanner;
    private final SemanticCacheService semanticCacheService;
    private final ModelRouter modelRouter;
    private final AuditProducer auditProducer;
    private final GatewayMetrics metrics;

    public GatewayOrchestrationService(
            PolicyEngine policyEngine,
            PromptInjectionDetector promptInjectionDetector,
            PiiDetector piiDetector,
            TokenCapValidator tokenCapValidator,
            OutputSchemaValidator outputSchemaValidator,
            UnsafeContentScanner unsafeContentScanner,
            SemanticCacheService semanticCacheService,
            ModelRouter modelRouter,
            AuditProducer auditProducer,
            GatewayMetrics metrics
    ) {
        this.policyEngine = policyEngine;
        this.promptInjectionDetector = promptInjectionDetector;
        this.piiDetector = piiDetector;
        this.tokenCapValidator = tokenCapValidator;
        this.outputSchemaValidator = outputSchemaValidator;
        this.unsafeContentScanner = unsafeContentScanner;
        this.semanticCacheService = semanticCacheService;
        this.modelRouter = modelRouter;
        this.auditProducer = auditProducer;
        this.metrics = metrics;
    }

    public ChatResponse handle(AuthPrincipal principal, ChatRequest request) {
        long start = System.currentTimeMillis();
        UUID requestId = UUID.randomUUID();
        metrics.recordRequest();

        int estimatedPromptTokens = tokenCapValidator.estimateTokens(request.prompt());

        PolicyDecision policyDecision = policyEngine.evaluate(principal.owner(), request.model(), estimatedPromptTokens);
        if (!policyDecision.allowed()) {
            metrics.recordPolicyDenied();
            publishAudit(requestId, principal, request, AuditDecision.BLOCKED_POLICY, policyDecision.reason(),
                    estimatedPromptTokens, null, elapsedMs(start), false, false);
            throw new PolicyViolationException(policyDecision.reason());
        }

        runInputGuardrails(request, requestId, principal, estimatedPromptTokens, start);

        Optional<CachedEntry> cached = semanticCacheService.lookup(request.model(), request.prompt());
        if (cached.isPresent()) {
            metrics.recordCacheHit();
            CachedEntry entry = cached.get();
            int latency = elapsedMs(start);
            publishAudit(requestId, principal, request, AuditDecision.CACHE_HIT, null,
                    entry.promptTokens(), entry.completionTokens(), latency, true, false);
            return new ChatResponse(requestId, request.model(), entry.completion(), true, false, latency);
        }
        metrics.recordCacheMiss();

        int maxTokens = request.maxTokens() != null ? request.maxTokens() : 500;
        ModelRouter.RoutedResponse routed;
        try {
            routed = modelRouter.route(request.model(), request.prompt(), maxTokens);
        } catch (RuntimeException e) {
            metrics.recordProviderUnavailable();
            publishAudit(requestId, principal, request, AuditDecision.PROVIDER_ERROR, e.getMessage(),
                    estimatedPromptTokens, null, elapsedMs(start), false, false);
            throw e;
        }

        if (routed.fallbackUsed()) {
            metrics.recordFallbackUsed();
        }

        ModelResponse modelResponse = routed.response();
        runOutputGuardrails(modelResponse.completion(), requestId, principal, request, estimatedPromptTokens, start);

        semanticCacheService.store(request.model(), request.prompt(), modelResponse.completion(),
                modelResponse.promptTokens(), modelResponse.completionTokens());

        int latency = elapsedMs(start);
        metrics.recordLatency(latency);
        publishAudit(requestId, principal, request,
                routed.fallbackUsed() ? AuditDecision.FALLBACK : AuditDecision.ALLOWED, null,
                modelResponse.promptTokens(), modelResponse.completionTokens(), latency, false, routed.fallbackUsed());

        return new ChatResponse(requestId, request.model(), modelResponse.completion(),
                false, routed.fallbackUsed(), latency);
    }

    private void runInputGuardrails(ChatRequest request, UUID requestId, AuthPrincipal principal,
                                     int estimatedPromptTokens, long start) {
        GuardrailResult result = tokenCapValidator.validate(request.prompt());
        if (!result.blocked()) {
            result = promptInjectionDetector.scan(request.prompt());
        }
        if (!result.blocked()) {
            result = piiDetector.scan(request.prompt());
        }
        if (result.blocked()) {
            metrics.recordGuardrailBlockedInput();
            publishAudit(requestId, principal, request, AuditDecision.BLOCKED_GUARDRAIL, result.reason(),
                    estimatedPromptTokens, null, elapsedMs(start), false, false);
            throw new GuardrailViolationException("input", result.reason());
        }
    }

    private void runOutputGuardrails(String completion, UUID requestId, AuthPrincipal principal,
                                      ChatRequest request, int estimatedPromptTokens, long start) {
        GuardrailResult result = outputSchemaValidator.validate(completion);
        if (!result.blocked()) {
            result = unsafeContentScanner.scan(completion);
        }
        if (result.blocked()) {
            metrics.recordGuardrailBlockedOutput();
            publishAudit(requestId, principal, request, AuditDecision.BLOCKED_GUARDRAIL, result.reason(),
                    estimatedPromptTokens, null, elapsedMs(start), false, false);
            throw new GuardrailViolationException("output", result.reason());
        }
    }

    private void publishAudit(UUID requestId, AuthPrincipal principal, ChatRequest request, AuditDecision decision,
                               String blockReason, Integer promptTokens, Integer completionTokens, int latencyMs,
                               boolean cacheHit, boolean fallbackUsed) {
        auditProducer.publish(new AuditEvent(
                requestId, principal.keyId(), request.model(), decision, blockReason,
                promptTokens, completionTokens, latencyMs, cacheHit, fallbackUsed
        ));
    }

    private int elapsedMs(long startMillis) {
        return (int) (System.currentTimeMillis() - startMillis);
    }
}

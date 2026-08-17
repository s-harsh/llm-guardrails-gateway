package com.harshvardhan.gateway.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Custom application metrics on top of the actuator/Prometheus defaults
 * (JVM, HTTP server timings, etc.), covering exactly what "What to Measure"
 * in the spec asks for: cache hit rate, fallback rate, guardrail block rate.
 */
@Component
public class GatewayMetrics {

    private final Counter requestsTotal;
    private final Counter cacheHits;
    private final Counter cacheMisses;
    private final Counter fallbackUsed;
    private final Counter policyDenied;
    private final Counter guardrailBlockedInput;
    private final Counter guardrailBlockedOutput;
    private final Counter rateLimited;
    private final Counter providerUnavailable;
    private final Counter auditWrites;
    private final Counter auditDlt;
    private final Timer requestLatency;

    public GatewayMetrics(MeterRegistry registry) {
        this.requestsTotal = Counter.builder("gateway_requests_total").register(registry);
        this.cacheHits = Counter.builder("gateway_cache_result_total").tag("result", "hit").register(registry);
        this.cacheMisses = Counter.builder("gateway_cache_result_total").tag("result", "miss").register(registry);
        this.fallbackUsed = Counter.builder("gateway_fallback_used_total").register(registry);
        this.policyDenied = Counter.builder("gateway_policy_denied_total").register(registry);
        this.guardrailBlockedInput = Counter.builder("gateway_guardrail_blocked_total").tag("stage", "input").register(registry);
        this.guardrailBlockedOutput = Counter.builder("gateway_guardrail_blocked_total").tag("stage", "output").register(registry);
        this.rateLimited = Counter.builder("gateway_rate_limited_total").register(registry);
        this.providerUnavailable = Counter.builder("gateway_provider_unavailable_total").register(registry);
        this.auditWrites = Counter.builder("gateway_audit_writes_total").register(registry);
        this.auditDlt = Counter.builder("gateway_audit_dlt_total").register(registry);
        this.requestLatency = Timer.builder("gateway_request_latency")
                .publishPercentiles(0.5, 0.95, 0.99)
                .register(registry);
    }

    public void recordRequest() {
        requestsTotal.increment();
    }

    public void recordCacheHit() {
        cacheHits.increment();
    }

    public void recordCacheMiss() {
        cacheMisses.increment();
    }

    public void recordFallbackUsed() {
        fallbackUsed.increment();
    }

    public void recordPolicyDenied() {
        policyDenied.increment();
    }

    public void recordGuardrailBlockedInput() {
        guardrailBlockedInput.increment();
    }

    public void recordGuardrailBlockedOutput() {
        guardrailBlockedOutput.increment();
    }

    public void recordRateLimited() {
        rateLimited.increment();
    }

    public void recordProviderUnavailable() {
        providerUnavailable.increment();
    }

    public void recordAuditWrite() {
        auditWrites.increment();
    }

    public void recordAuditDlt() {
        auditDlt.increment();
    }

    public void recordLatency(long millis) {
        requestLatency.record(millis, TimeUnit.MILLISECONDS);
    }
}

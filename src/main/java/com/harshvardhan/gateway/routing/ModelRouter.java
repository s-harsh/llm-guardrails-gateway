package com.harshvardhan.gateway.routing;

import com.harshvardhan.gateway.exception.GatewayExceptions.AllProvidersUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * Routes each request across the configured provider list in priority order:
 * timeout -> retry (per-provider) -> circuit breaker (per-provider) -> fall
 * through to the next provider. This is the "simple weighted-scoring router"
 * the spec calls for — weight = position in gateway.routing.providers — with
 * a learned/ML-based router explicitly deferred as a stretch goal, not v1.
 */
@Service
public class ModelRouter {

    private static final Logger log = LoggerFactory.getLogger(ModelRouter.class);

    private final Map<String, ModelProvider> providersById;
    private final List<String> routingOrder;
    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    @Value("${gateway.routing.timeout-ms:4000}")
    private long timeoutMs;

    public ModelRouter(
            List<ModelProvider> providers,
            CircuitBreakerRegistry circuitBreakerRegistry,
            RetryRegistry retryRegistry,
            @Value("${gateway.routing.providers:mock-primary,mock-secondary}") String routingOrderConfig
    ) {
        this.providersById = new LinkedHashMap<>();
        providers.forEach(p -> providersById.put(p.id(), p));
        this.routingOrder = List.of(routingOrderConfig.split(","));
        this.circuitBreakerRegistry = circuitBreakerRegistry;
        this.retryRegistry = retryRegistry;
    }

    public record RoutedResponse(ModelResponse response, boolean fallbackUsed) {
    }

    public RoutedResponse route(String model, String prompt, int maxTokens) {
        Exception lastFailure = null;

        for (int i = 0; i < routingOrder.size(); i++) {
            String providerId = routingOrder.get(i);
            ModelProvider provider = providersById.get(providerId);
            if (provider == null) {
                continue;
            }

            try {
                ModelResponse response = callWithResilience(provider, model, prompt, maxTokens);
                return new RoutedResponse(response, i > 0);
            } catch (Exception e) {
                lastFailure = e;
                log.warn("Provider '{}' failed, trying next in routing order: {}", providerId, e.toString());
            }
        }

        throw new AllProvidersUnavailableException("All configured model providers failed", lastFailure);
    }

    private ModelResponse callWithResilience(ModelProvider provider, String model, String prompt, int maxTokens)
            throws Exception {
        CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(provider.id());
        Retry retry = retryRegistry.retry(provider.id());

        Supplier<ModelResponse> withTimeout = () -> callWithTimeout(provider, model, prompt, maxTokens);
        Supplier<ModelResponse> withRetry = Retry.decorateSupplier(retry, withTimeout);
        Supplier<ModelResponse> withCircuitBreaker = CircuitBreaker.decorateSupplier(circuitBreaker, withRetry);

        return withCircuitBreaker.get();
    }

    private ModelResponse callWithTimeout(ModelProvider provider, String model, String prompt, int maxTokens) {
        Future<ModelResponse> future = executor.submit(() -> provider.complete(model, prompt, maxTokens));
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new ProviderTimeoutException(provider.id() + " timed out after " + timeoutMs + "ms");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProviderTimeoutException(provider.id() + " interrupted");
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        }
    }

    public static class ProviderTimeoutException extends RuntimeException {
        public ProviderTimeoutException(String message) {
            super(message);
        }
    }
}

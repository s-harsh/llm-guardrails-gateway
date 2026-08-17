package com.harshvardhan.gateway.routing;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Stands in for a real LLM API so the gateway is fully runnable, load-testable,
 * and chaos-testable without a paid API key. {@link #setFailing} is what the
 * chaos test flips mid-run to simulate "a model provider goes down" and
 * exercise the router's circuit-breaker/fallback path deterministically —
 * an external provider can't be killed on demand, but this can.
 */
public class MockModelProvider implements ModelProvider {

    private final String id;
    private final int baseLatencyMs;
    private final int jitterMs;
    private final AtomicBoolean failing = new AtomicBoolean(false);

    public MockModelProvider(String id, int baseLatencyMs, int jitterMs) {
        this.id = id;
        this.baseLatencyMs = baseLatencyMs;
        this.jitterMs = jitterMs;
    }

    @Override
    public String id() {
        return id;
    }

    public void setFailing(boolean failing) {
        this.failing.set(failing);
    }

    public boolean isFailing() {
        return failing.get();
    }

    @Override
    public ModelResponse complete(String model, String prompt, int maxTokens) {
        if (failing.get()) {
            throw new ProviderUnavailableException(id + " is simulating an outage");
        }

        int latency = baseLatencyMs + ThreadLocalRandom.current().nextInt(jitterMs + 1);
        try {
            Thread.sleep(latency);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        int promptTokens = Math.max(1, prompt.length() / 4);
        String completion = "[%s/%s] deterministic mock completion for a %d-token prompt."
                .formatted(id, model, promptTokens);
        int completionTokens = Math.min(maxTokens, Math.max(1, completion.length() / 4));

        return new ModelResponse(id, completion, promptTokens, completionTokens);
    }

    public static class ProviderUnavailableException extends RuntimeException {
        public ProviderUnavailableException(String message) {
            super(message);
        }
    }
}

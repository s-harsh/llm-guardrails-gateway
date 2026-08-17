package com.harshvardhan.gateway.routing;

/** One backing LLM provider (or a mock standing in for one). */
public interface ModelProvider {

    /** Stable id used in routing config, metrics labels, and audit events. */
    String id();

    ModelResponse complete(String model, String prompt, int maxTokens);
}

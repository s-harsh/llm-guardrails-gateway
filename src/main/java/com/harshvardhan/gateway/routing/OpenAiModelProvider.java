package com.harshvardhan.gateway.routing;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Real provider, wired in only when OPENAI_API_KEY is set (see RoutingConfig).
 * Kept intentionally thin — the gateway's job is auth/policy/guardrails/
 * routing, not being an OpenAI SDK.
 */
public class OpenAiModelProvider implements ModelProvider {

    private final RestClient restClient;
    private final String apiKey;
    private final String defaultModel;

    public OpenAiModelProvider(String apiKey, String defaultModel) {
        this.apiKey = apiKey;
        this.defaultModel = defaultModel;
        this.restClient = RestClient.builder()
                .baseUrl("https://api.openai.com/v1")
                .build();
    }

    @Override
    public String id() {
        return "openai";
    }

    @Override
    @SuppressWarnings("unchecked")
    public ModelResponse complete(String model, String prompt, int maxTokens) {
        String effectiveModel = (model == null || model.isBlank()) ? defaultModel : model;

        Map<String, Object> body = Map.of(
                "model", effectiveModel,
                "max_tokens", maxTokens,
                "messages", List.of(Map.of("role", "user", "content", prompt))
        );

        Map<String, Object> response = restClient.post()
                .uri("/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        List<Map<String, Object>> choices = (List<Map<String, Object>>) response.get("choices");
        Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
        String completion = (String) message.get("content");

        Map<String, Object> usage = (Map<String, Object>) response.get("usage");
        int promptTokens = ((Number) usage.getOrDefault("prompt_tokens", 0)).intValue();
        int completionTokens = ((Number) usage.getOrDefault("completion_tokens", 0)).intValue();

        return new ModelResponse(id(), completion, promptTokens, completionTokens);
    }
}

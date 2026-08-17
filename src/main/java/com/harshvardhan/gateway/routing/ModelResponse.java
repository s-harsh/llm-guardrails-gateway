package com.harshvardhan.gateway.routing;

public record ModelResponse(String providerId, String completion, int promptTokens, int completionTokens) {
}

package com.harshvardhan.gateway.audit;

import java.util.UUID;

/** The message published to Kafka for every gateway decision. */
public record AuditEvent(
        UUID requestId,
        String apiKeyId,
        String model,
        AuditDecision decision,
        String blockReason,
        Integer promptTokens,
        Integer completionTokens,
        Integer latencyMs,
        boolean cacheHit,
        boolean fallbackUsed
) {
}

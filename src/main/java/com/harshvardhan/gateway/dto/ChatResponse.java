package com.harshvardhan.gateway.dto;

import java.util.UUID;

public record ChatResponse(
        UUID requestId,
        String model,
        String completion,
        boolean cacheHit,
        boolean fallbackUsed,
        int latencyMs
) {
}

package com.harshvardhan.gateway.cache;

public record CachedEntry(
        float[] embedding,
        String completion,
        int promptTokens,
        int completionTokens,
        long expiresAtEpochMs
) {
    public boolean isExpired() {
        return System.currentTimeMillis() > expiresAtEpochMs;
    }
}

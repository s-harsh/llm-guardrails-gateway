package com.harshvardhan.gateway.audit;

public enum AuditDecision {
    ALLOWED,
    BLOCKED_POLICY,
    BLOCKED_GUARDRAIL,
    CACHE_HIT,
    FALLBACK,
    PROVIDER_ERROR
}

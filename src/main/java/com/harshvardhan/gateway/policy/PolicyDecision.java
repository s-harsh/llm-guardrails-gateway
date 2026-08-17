package com.harshvardhan.gateway.policy;

public record PolicyDecision(boolean allowed, String reason, Integer maxTokens) {

    public static final PolicyDecision ALLOW_NO_RULE = new PolicyDecision(true, "no_matching_rule_default_allow", null);

    public static PolicyDecision deny(String reason) {
        return new PolicyDecision(false, reason, null);
    }

    public static PolicyDecision allow(String reason, Integer maxTokens) {
        return new PolicyDecision(true, reason, maxTokens);
    }
}

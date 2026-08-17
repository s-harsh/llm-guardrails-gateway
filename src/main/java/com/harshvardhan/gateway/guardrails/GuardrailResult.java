package com.harshvardhan.gateway.guardrails;

public record GuardrailResult(boolean blocked, String reason) {

    public static final GuardrailResult PASS = new GuardrailResult(false, null);

    public static GuardrailResult block(String reason) {
        return new GuardrailResult(true, reason);
    }
}

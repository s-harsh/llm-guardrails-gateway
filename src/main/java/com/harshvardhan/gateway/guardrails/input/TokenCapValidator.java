package com.harshvardhan.gateway.guardrails.input;

import com.harshvardhan.gateway.guardrails.GuardrailResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Approximates token count as characters / 4 (the common rule-of-thumb for
 * English text) rather than pulling in a full tokenizer for a size cap check —
 * good enough for an admission-control guardrail, not for billing.
 */
@Component
public class TokenCapValidator {

    @Value("${gateway.guardrails.max-prompt-tokens:2000}")
    private int maxPromptTokens;

    public GuardrailResult validate(String prompt) {
        int estimatedTokens = estimateTokens(prompt);
        if (estimatedTokens > maxPromptTokens) {
            return GuardrailResult.block(
                    "token_cap_exceeded:%d>%d".formatted(estimatedTokens, maxPromptTokens));
        }
        return GuardrailResult.PASS;
    }

    public int estimateTokens(String text) {
        return Math.max(1, text.length() / 4);
    }
}

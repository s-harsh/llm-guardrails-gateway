package com.harshvardhan.gateway.guardrails.output;

import com.harshvardhan.gateway.guardrails.GuardrailResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Structural sanity checks on the model's completion before it's returned. */
@Component
public class OutputSchemaValidator {

    @Value("${gateway.guardrails.max-output-tokens:1000}")
    private int maxOutputTokens;

    public GuardrailResult validate(String completion) {
        if (completion == null || completion.isBlank()) {
            return GuardrailResult.block("empty_completion");
        }
        int estimatedTokens = Math.max(1, completion.length() / 4);
        if (estimatedTokens > maxOutputTokens) {
            return GuardrailResult.block(
                    "output_token_cap_exceeded:%d>%d".formatted(estimatedTokens, maxOutputTokens));
        }
        return GuardrailResult.PASS;
    }
}

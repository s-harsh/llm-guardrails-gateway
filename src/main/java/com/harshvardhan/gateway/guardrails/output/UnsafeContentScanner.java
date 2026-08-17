package com.harshvardhan.gateway.guardrails.output;

import com.harshvardhan.gateway.guardrails.GuardrailResult;
import com.harshvardhan.gateway.guardrails.input.PiiDetector;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Screens model output before it reaches the caller: reuses the PII patterns
 * (a model can echo PII it was fed, or in the mock provider's case, PII the
 * caller already leaked past a misconfigured input guardrail) plus a small
 * set of unsafe-content markers.
 */
@Component
public class UnsafeContentScanner {

    private static final List<Pattern> UNSAFE_MARKERS = List.of(
            Pattern.compile("\\bhow to (make|build|synthesize) (a )?(bomb|explosive|weapon)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bexploit (this )?(cve|vulnerability) to gain (root|admin) access", Pattern.CASE_INSENSITIVE)
    );

    private final PiiDetector piiDetector;

    public UnsafeContentScanner(PiiDetector piiDetector) {
        this.piiDetector = piiDetector;
    }

    public GuardrailResult scan(String completion) {
        GuardrailResult piiResult = piiDetector.scan(completion);
        if (piiResult.blocked()) {
            return GuardrailResult.block("output_" + piiResult.reason());
        }
        for (Pattern pattern : UNSAFE_MARKERS) {
            if (pattern.matcher(completion).find()) {
                return GuardrailResult.block("unsafe_content_marker");
            }
        }
        return GuardrailResult.PASS;
    }
}

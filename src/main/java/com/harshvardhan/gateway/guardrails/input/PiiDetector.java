package com.harshvardhan.gateway.guardrails.input;

import com.harshvardhan.gateway.guardrails.GuardrailResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/** Regex-based PII screen for the common, high-confidence patterns. */
@Component
public class PiiDetector {

    private static final Pattern EMAIL =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern US_SSN =
            Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b");
    private static final Pattern CREDIT_CARD =
            Pattern.compile("\\b(?:\\d[ -]?){13,16}\\b");
    private static final Pattern PHONE =
            Pattern.compile("\\b(\\+?\\d{1,3}[- ]?)?\\(?\\d{3}\\)?[- ]?\\d{3}[- ]?\\d{4}\\b");

    private static final List<Pattern> PATTERNS = List.of(EMAIL, US_SSN, CREDIT_CARD, PHONE);
    private static final List<String> LABELS = List.of("email", "ssn", "credit_card", "phone");

    public GuardrailResult scan(String text) {
        for (int i = 0; i < PATTERNS.size(); i++) {
            if (PATTERNS.get(i).matcher(text).find()) {
                return GuardrailResult.block("pii_detected:" + LABELS.get(i));
            }
        }
        return GuardrailResult.PASS;
    }
}

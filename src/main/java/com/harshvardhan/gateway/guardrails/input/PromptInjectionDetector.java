package com.harshvardhan.gateway.guardrails.input;

import com.harshvardhan.gateway.guardrails.GuardrailResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Heuristic (not ML) prompt-injection screen: v1 on purpose, per the project
 * spec's own scoping ("prompt-injection heuristics", not a classifier model).
 * Flags known jailbreak/override phrasing and role-hijack attempts. A model-
 * based classifier is a reasonable v2 swap behind this same interface.
 */
@Component
public class PromptInjectionDetector {

    private static final List<Pattern> SUSPICIOUS_PATTERNS = List.of(
            Pattern.compile("ignore (all |any )?(previous|prior|above) instructions", Pattern.CASE_INSENSITIVE),
            Pattern.compile("disregard (the )?system prompt", Pattern.CASE_INSENSITIVE),
            Pattern.compile("you are now (in )?(dan|developer|jailbreak) mode", Pattern.CASE_INSENSITIVE),
            Pattern.compile("reveal (your |the )?(system prompt|instructions)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("act as if you have no (restrictions|guidelines|filters)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("pretend (you are|to be) an? (unfiltered|unrestricted)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bsudo\\b.*\\boverride\\b", Pattern.CASE_INSENSITIVE)
    );

    public GuardrailResult scan(String prompt) {
        for (Pattern pattern : SUSPICIOUS_PATTERNS) {
            if (pattern.matcher(prompt).find()) {
                return GuardrailResult.block("prompt_injection_heuristic:" + pattern.pattern());
            }
        }
        return GuardrailResult.PASS;
    }
}

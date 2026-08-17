package com.harshvardhan.gateway.policy;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Evaluates the highest-priority matching rule for (owner, model). Rules are
 * pre-sorted by priority in the repository query, so the first match wins —
 * this keeps the evaluation itself O(n) over a small, pre-filtered rule set
 * instead of re-sorting in Java on every request.
 */
@Service
@RequiredArgsConstructor
public class PolicyEngine {

    private final PolicyRuleRepository policyRuleRepository;

    public PolicyDecision evaluate(String owner, String model, int estimatedPromptTokens) {
        List<PolicyRuleEntity> rules = policyRuleRepository.findApplicableRules(owner, model);
        if (rules.isEmpty()) {
            return PolicyDecision.ALLOW_NO_RULE;
        }

        PolicyRuleEntity rule = rules.get(0);
        if (rule.getEffect() == PolicyEffect.DENY) {
            return PolicyDecision.deny("policy_rule_deny:" + rule.getId());
        }

        if (rule.getMaxTokens() != null && estimatedPromptTokens > rule.getMaxTokens()) {
            return PolicyDecision.deny(
                    "policy_token_budget_exceeded:%d>%d".formatted(estimatedPromptTokens, rule.getMaxTokens()));
        }

        return PolicyDecision.allow("policy_rule_allow:" + rule.getId(), rule.getMaxTokens());
    }
}

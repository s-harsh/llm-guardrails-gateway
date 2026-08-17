package com.harshvardhan.gateway.policy;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "policy_rule")
@Getter
@Setter
@NoArgsConstructor
public class PolicyRuleEntity {

    @Id
    @GeneratedValue
    private UUID id;

    /** Null = applies to any owner. */
    private String owner;

    /** Null = applies to any model. */
    private String model;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PolicyEffect effect;

    @Column(name = "max_tokens")
    private Integer maxTokens;

    @Column(name = "cost_ceiling_usd")
    private BigDecimal costCeilingUsd;

    @Column(nullable = false)
    private int priority = 0;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}

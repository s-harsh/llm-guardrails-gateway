package com.harshvardhan.gateway.audit;

import com.harshvardhan.gateway.metrics.GatewayMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Component;

/**
 * Writes every published audit event to Postgres. Idempotent by construction:
 * request_id has a UNIQUE constraint (see V1__init.sql), and a redelivery
 * after a rebalance or retry hits a DataIntegrityViolationException here,
 * which is swallowed as "already recorded" rather than surfaced as an error.
 * {@literal @}RetryableTopic gives us 3 retries with backoff before the event
 * lands on the DLT for manual inspection, satisfying the "Kafka-based async
 * audit pipeline with idempotent consumer + DLQ" requirement without hand-
 * rolling retry-topic wiring.
 */
@Component
public class AuditConsumer {

    private static final Logger log = LoggerFactory.getLogger(AuditConsumer.class);

    private final AuditLogRepository auditLogRepository;
    private final GatewayMetrics metrics;

    public AuditConsumer(AuditLogRepository auditLogRepository, GatewayMetrics metrics) {
        this.auditLogRepository = auditLogRepository;
        this.metrics = metrics;
    }

    @RetryableTopic(
            attempts = "3",
            backoff = @Backoff(delay = 500, multiplier = 2.0),
            autoCreateTopics = "true"
    )
    @KafkaListener(topics = AuditTopics.AUDIT_EVENTS, groupId = "${spring.kafka.consumer.group-id}")
    public void consume(AuditEvent event) {
        if (auditLogRepository.existsByRequestId(event.requestId())) {
            log.debug("Duplicate delivery for request {}, skipping", event.requestId());
            return;
        }

        AuditLogEntity entity = new AuditLogEntity();
        entity.setRequestId(event.requestId());
        entity.setApiKeyId(event.apiKeyId());
        entity.setModel(event.model());
        entity.setDecision(event.decision().name());
        entity.setBlockReason(event.blockReason());
        entity.setPromptTokens(event.promptTokens());
        entity.setCompletionTokens(event.completionTokens());
        entity.setLatencyMs(event.latencyMs());
        entity.setCacheHit(event.cacheHit());
        entity.setFallbackUsed(event.fallbackUsed());

        try {
            auditLogRepository.save(entity);
            metrics.recordAuditWrite();
        } catch (DataIntegrityViolationException e) {
            log.debug("Concurrent duplicate delivery for request {}, ignoring", event.requestId());
        }
    }

    @DltHandler
    public void handleDlt(AuditEvent event) {
        log.error("Audit event for request {} exhausted retries and landed on the DLT: {}",
                event.requestId(), event);
        metrics.recordAuditDlt();
    }
}

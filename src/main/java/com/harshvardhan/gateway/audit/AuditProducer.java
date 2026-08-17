package com.harshvardhan.gateway.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditProducer {

    private static final Logger log = LoggerFactory.getLogger(AuditProducer.class);

    private final KafkaTemplate<String, AuditEvent> kafkaTemplate;

    public AuditProducer(@Qualifier("auditEventKafkaTemplate") KafkaTemplate<String, AuditEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    /**
     * Keyed by requestId so all retries/redeliveries for the same request
     * land on the same partition, which is what makes idempotent consumption
     * on the other side straightforward.
     */
    public void publish(AuditEvent event) {
        kafkaTemplate.send(AuditTopics.AUDIT_EVENTS, event.requestId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish audit event for request {}", event.requestId(), ex);
                    }
                });
    }
}

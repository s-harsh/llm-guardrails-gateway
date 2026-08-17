# ADR-0004: Idempotent audit consumption via a unique constraint, DLQ via @RetryableTopic

## Status
Accepted

## Context
Every gateway decision (allowed, blocked, cache hit, fallback) is published to Kafka and must land in Postgres exactly-once for audit purposes, even though the consumer side is at-least-once by construction (rebalances and retries can redeliver a message). The spec calls for an idempotent consumer plus a dead-letter queue.

## Decision
- **Idempotency**: every `AuditEvent` carries the same `requestId` used as the Kafka message key (so retries/redeliveries land on the same partition) and as the audit_log table's UNIQUE constraint. `AuditConsumer` checks `existsByRequestId` before inserting, and also catches `DataIntegrityViolationException` on the insert itself to close the race between the check and a concurrent duplicate delivery.
- **DLQ**: `@RetryableTopic` (Spring Kafka) handles retry-topic creation, backoff, and DLT routing declaratively — 3 attempts with exponential backoff, then the event lands on the dead-letter topic and `@DltHandler` logs it and increments a metric, rather than hand-rolling retry-topic wiring.

## Consequences
- A message redelivered for any reason (consumer crash before offset commit, rebalance, producer retry) does not create a duplicate audit row.
- Poison messages (a malformed event, a schema mismatch) don't block the partition — they exhaust retries and move to the DLT, where they're visible via `gateway_audit_dlt_total` instead of silently disappearing or wedging the consumer group.
- The producer sets `acks=all` and `enable.idempotence=true` (see `application.yml`) so the "zero duplicate/lost audit events" requirement is enforced on the write side too, not just the read side.

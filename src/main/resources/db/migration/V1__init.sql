CREATE TABLE api_key (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    key_id          VARCHAR(64) NOT NULL UNIQUE,
    secret_hash     VARCHAR(255) NOT NULL,
    owner           VARCHAR(128) NOT NULL,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE policy_rule (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner           VARCHAR(128),
    model           VARCHAR(128),
    effect          VARCHAR(16) NOT NULL,           -- ALLOW | DENY
    max_tokens      INTEGER,
    cost_ceiling_usd NUMERIC(10,4),
    priority        INTEGER NOT NULL DEFAULT 0,
    active          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Policy lookups filter by owner+model on every request; this index keeps that
-- lookup an index scan instead of a sequential scan as policy_rule grows.
CREATE INDEX idx_policy_rule_owner_model ON policy_rule (owner, model) WHERE active = TRUE;

CREATE TABLE audit_log (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    request_id      UUID NOT NULL UNIQUE,
    api_key_id      VARCHAR(64) NOT NULL,
    model           VARCHAR(128),
    decision        VARCHAR(32) NOT NULL,           -- ALLOWED | BLOCKED_POLICY | BLOCKED_GUARDRAIL | CACHE_HIT | FALLBACK
    block_reason    VARCHAR(255),
    prompt_tokens   INTEGER,
    completion_tokens INTEGER,
    latency_ms      INTEGER,
    cache_hit       BOOLEAN NOT NULL DEFAULT FALSE,
    fallback_used   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The dashboard's primary query is "recent events for a given key", so a
-- composite index in that exact order avoids a sort/filter over the whole table.
CREATE INDEX idx_audit_log_key_created_at ON audit_log (api_key_id, created_at DESC);

-- request_id is already UNIQUE (implicit btree index) and is what the Kafka
-- consumer uses for idempotent upserts on redelivery.

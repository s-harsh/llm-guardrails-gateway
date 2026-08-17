# ADR-0005: Redis token bucket via a single Lua script, not app-side counters

## Status
Accepted

## Context
Per-API-key rate limiting has to be correct under concurrent requests for the same key across multiple gateway instances. A naive GET-then-SET from the JVM (read the bucket, compute new token count, write it back) races: two concurrent requests can both read the same token count before either writes, both "succeed," and the bucket over-admits.

## Decision
The whole check-and-decrement runs as one Lua script executed atomically inside Redis (`RateLimiter.BUCKET_SCRIPT`): read the bucket's token count and last-refill timestamp, compute the refill since last access, decide admit/deny, write the new state back — all in a single round trip with no window for a race between gateway instances.

## Consequences
- Correct under concurrency and horizontally scalable — any number of gateway instances share the same Redis-backed bucket per key with no coordination beyond Redis itself.
- One Redis round trip per request on the hot path; acceptable at this scale, and the same tradeoff every Redis-backed rate limiter makes.
- Capacity and refill rate are configurable per-deployment (`gateway.rate-limit.*`) but not currently per-key; per-key overrides (e.g., a higher tier for a specific customer) would mean reading limits from Postgres before invoking the script — a straightforward extension, not a redesign.

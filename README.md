# LLM Guardrails & Reliability Gateway

A production-style API gateway that sits in front of one or more LLM providers and enforces authentication, rate limiting, policy rules, prompt-injection and PII detection, output validation, multi-model fallback, and full audit logging — with real load-test numbers behind every claim.

This is a scoped, shippable project on purpose: the guardrails gateway, complete, rather than a partially-built mega-platform combining routing, eval/CI-CD, and observability. See [ADR-0001](docs/adr/0001-scope-mvp-not-mega-platform.md).

## Architecture

```
Client --> Gateway (Spring Boot)
           |-- Auth / rate limit (Redis token bucket)
           |-- Policy engine (allow/deny, budgets)
           |-- Input guardrails (injection, PII, token cap)
           |
           v
     Semantic cache (Redis) --hit--> return cached response
           |miss
           v
     Model router --> mock-primary / mock-secondary / (openai)
           |         (timeout -> retry -> circuit breaker -> fallback)
           v
     Output guardrails (schema, safety) --> response to client

     Async: every decision --> Kafka --> audit consumer --> Postgres
                                     --> metrics --> Prometheus/Grafana
                                     --> traces --> OpenTelemetry/Jaeger
```

## Tech stack

| Layer | Choice | Why |
|---|---|---|
| Gateway service | Java 21 + Spring Boot 3 | Reuses real production patterns (retries, circuit breakers via Resilience4j) instead of a toy framework. |
| Async / eventing | Kafka | Audit pipeline with idempotent consumer + DLQ; keyed by request ID for ordered per-request redelivery. |
| Cache / rate limit | Redis | Token-bucket rate limiting (atomic Lua script) + semantic cache backing store. |
| Persistence | PostgreSQL + Flyway | Audit log and policy config, with indexes chosen for the actual query patterns — see [V1__init.sql](src/main/resources/db/migration/V1__init.sql). |
| Routing/resilience | Resilience4j | Per-provider circuit breaker + retry, wrapped in a virtual-thread timeout. |
| Observability | Micrometer + Prometheus + Grafana + OpenTelemetry/Jaeger | Real dashboards and traces, not just log lines. |
| Load testing | k6 | Actual p50/p95/p99 numbers — see [Benchmark results](#benchmark-results) below. |

## What's in scope (and what isn't)

Built: auth, per-key rate limiting, a policy engine (allow/deny by owner/model/token budget), input guardrails (prompt-injection heuristics, PII detection, token caps), output guardrails (schema + unsafe-content scan), multi-model routing with timeout → retry → circuit breaker → fallback, a semantic cache with a measured hit rate, a Kafka-based async audit pipeline with idempotent consumer + DLQ, Prometheus/Grafana/OpenTelemetry observability, and a load + chaos test harness.

Explicitly deferred to v2: the LLM eval/regression-gate CI/CD pipeline, self-healing RAG tooling, and a learned/ML-based router (the router here is a simple priority-ordered fallback chain, not a scoring model — see [ADR-0002](docs/adr/0002-mock-provider-for-load-and-chaos-testing.md)).

## Running locally

```bash
docker compose up -d --build
```

That starts Postgres, Redis, Kafka (KRaft, single node), Jaeger, Prometheus, Grafana, and the gateway itself. On first boot the gateway seeds a demo API key from `GATEWAY_SEED_KEYS` (default `demo-key` / `demo-secret`).

```bash
curl -s http://localhost:8080/v1/chat \
  -H "Content-Type: application/json" \
  -H "X-Api-Key-Id: demo-key" \
  -H "X-Api-Key-Secret: demo-secret" \
  -d '{"model": "mock-model", "prompt": "Summarize the quarterly revenue report in three bullet points.", "maxTokens": 200}'
```

- Swagger UI: http://localhost:8080/swagger-ui.html
- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 (anonymous admin access enabled for local use)
- Jaeger UI: http://localhost:16686
- Postman collection: [postman/LLM-Gateway.postman_collection.json](postman/LLM-Gateway.postman_collection.json)

A real provider can be wired in alongside the mocks by setting `OPENAI_API_KEY` — see [.env.example](.env.example) and [ADR-0002](docs/adr/0002-mock-provider-for-load-and-chaos-testing.md).

## Load & chaos testing

```bash
k6 run -e INSTANCES=1 k6/load-test.js
k6 run -e INSTANCES=3 k6/load-test.js
k6 run -e INSTANCES=5 k6/load-test.js
k6 run k6/chaos-test.js        # kills mock-primary ~20s in, restores it ~40s in
k6 run k6/guardrail-test.js    # seeded bad-input set: measures guardrail block rate
```

`INSTANCES` scales the virtual-user count to approximate what 1/3/5 gateway instances would see in aggregate — this is a single-machine benchmark, not a multi-node deployment; see the honesty note in [Benchmark results](#benchmark-results).

The load and chaos scripts spread traffic across 50 seeded API keys (`loadtest-0`…`loadtest-49`) rather than the single default `demo-key`, so the benchmark measures gateway/router/cache throughput rather than immediately saturating one key's rate-limit bucket (a single shared key under concurrent load will legitimately get rate-limited — that's the rate limiter working correctly, just not what a throughput benchmark is trying to measure). Seed them before load testing:

```bash
GATEWAY_SEED_KEYS=$(python3 -c "print(','.join(f'loadtest-{i}:secret{i}:loadtest-user-{i}' for i in range(50)))"),demo-key:demo-secret:demo-user \
  docker compose up -d gateway
```

## Benchmark results

_Measured on `docker compose up` running on a single Windows/Docker Desktop development machine — not a multi-node production cluster. These are real, k6-measured numbers, not estimates, but they reflect gateway overhead (auth, guardrails, cache lookup, routing, async audit publish) plus simulated mock-provider latency, not a specific real model provider's latency. See [ADR-0002](docs/adr/0002-mock-provider-for-load-and-chaos-testing.md)._

### Throughput & latency

VU count is used as a proxy for "1/3/5 instances" on a single container — this measures how the gateway holds up under increasing concurrent load, **not** linear horizontal-scaling throughput (an actual multi-instance benchmark would need the [k8s manifests](k8s/) deployed behind a real load balancer, which this local run doesn't do).

| Simulated instances | VUs | Throughput | Avg latency | p95 latency | Errors |
|---:|---:|---:|---:|---:|---:|
| 1 | 20 | 23.9 req/s | 632 ms | 1.08 s | 0% |
| 3 | 60 | 30.3 req/s | 1.76 s | 2.95 s | 0% |
| 5 | 100 | 37.8 req/s | 2.41 s | 3.93 s | 0% |

0% `http_req_failed` at every concurrency level — reproduce with `k6 run -e INSTANCES=<1|3|5> k6/load-test.js`.

### Semantic cache

- Cold request (cache miss): ~156 ms
- Cache hit: ~15 ms — roughly **10x faster**
- Cache hit rate hit 100% in the load test because the test pool cycles through 5 fixed prompts; that demonstrates the mechanism is correct (near-duplicate prompts are caught, see [HashingEmbeddingProviderTest](src/test/java/com/harshvardhan/gateway/cache/HashingEmbeddingProviderTest.java)), not a claim about hit rates against diverse real traffic.

### Chaos test — kill `mock-primary` ~20s into a 60s run, restore at ~40s

- **0% request failures** for the entire run — every request during the outage was served by the fallback path
- **18.38%** of all requests (429 of 2,335) used the fallback provider, consistent with a ~20s outage inside a 60s window
- The circuit breaker opened after crossing its failure-rate threshold and closed again cleanly once `mock-primary` was restored

Reproduce with `k6 run k6/chaos-test.js`.

### Guardrails

- **100% block rate** (8/8) on a seeded set of prompt-injection and PII test inputs
- **0% false-positive rate** (0/4) on a clean-prompt control set

Reproduce with `k6 run k6/guardrail-test.js`. One real bug this testing found: the credit-card PII regex (13-16 consecutive digits) false-positived on `Math.random()`'s decimal output when an earlier version of the chaos test embedded it directly into prompt text — fixed by using non-numeric test tokens, and left here as a documented regex limitation rather than silently patched out of the history.

### Audit pipeline correctness

- 10,881 audit events published across all test runs above
- **10,881 distinct `request_id` rows** in Postgres — zero duplicates despite concurrent load, retries, and redeliveries
- Kafka consumer lag: **0** (`kafka-consumer-groups.sh --describe`, `CURRENT-OFFSET == LOG-END-OFFSET`)

## Repo checklist

- [x] Architecture diagram (above)
- [x] 5 ADRs — [docs/adr/](docs/adr/)
- [x] OpenAPI/Swagger docs — runtime at `/swagger-ui.html`, plus a Postman collection
- [x] Benchmark results with real numbers — [above](#benchmark-results)
- [x] "How to run locally" in one command — `docker compose up -d --build`
- [x] k8s manifests (prod-style) — [k8s/](k8s/)
- [ ] Demo GIF/Loom walkthrough — not recorded yet

## Project layout

```
src/main/java/com/harshvardhan/gateway/
  auth/        API key auth, Redis token-bucket rate limiter
  policy/      Allow/deny policy engine (owner/model/token-budget rules)
  guardrails/  Input (prompt injection, PII, token cap) and output (schema, unsafe content) checks
  routing/     ModelProvider interface, mock + OpenAI implementations, resilient router
  cache/       Semantic cache (feature-hashing embeddings + cosine similarity)
  audit/       Kafka producer/consumer, idempotent + DLQ-backed audit log
  metrics/     Custom Micrometer metrics (cache hit rate, fallback rate, guardrail blocks)
  service/     Orchestration tying the pipeline together
  controller/  POST /v1/chat
```

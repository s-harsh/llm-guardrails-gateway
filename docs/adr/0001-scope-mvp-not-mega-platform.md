# ADR-0001: Ship a scoped Guardrails Gateway, not the combined eval/routing/observability platform

## Status
Accepted

## Context
An earlier direction fused a guardrails gateway, an eval/regression CI-CD pipeline, multi-model routing, semantic caching, and full observability into one platform. That's a multi-month build for a solo, part-time effort, and the realistic failure mode is an impressive README describing a system that never fully runs end to end.

## Decision
Ship one piece — the Guardrails & Reliability Gateway — completely: auth, rate limiting, policy engine, input/output guardrails, multi-model routing with fallback, a semantic cache, an async audit pipeline, and real load-test numbers. The eval/regression-gate CI/CD pipeline is explicitly deferred as a v2, separately-shippable milestone.

## Consequences
- Every component in this repo is runnable and load-tested; nothing is a stub described only in prose.
- The eval/CI-CD pipeline (golden-question regression tests blocking deploys) is not in this repo. It is a natural, well-scoped follow-on once this gateway is live.
- This also means the project extends existing production experience (auth, RBAC, audit, security) into AI infrastructure, rather than starting from an unfamiliar ML-heavy domain.

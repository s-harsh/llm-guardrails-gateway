# ADR-0002: A first-class mock model provider, not just a real-API integration

## Status
Accepted

## Context
The gateway needs to be load-tested at 1/3/5 instances and chaos-tested by "killing a dependency mid-load-test" (per the spec's own requirements). A real external LLM provider (a) costs money per request at load-test volume, (b) has its own rate limits that would cap the benchmark before the gateway itself is the bottleneck, and (c) cannot be deterministically "killed" on demand for the chaos test.

## Decision
`ModelProvider` is an interface. `MockModelProvider` is a first-class implementation — not a test double — with configurable latency/jitter and a `setFailing()` toggle exposed through `ChaosController` (`/admin/chaos/{providerId}/fail`). `OpenAiModelProvider` is a second, real implementation wired in only when `OPENAI_API_KEY` is set (see `RoutingConfig`), so the same routing/fallback/circuit-breaker code path is exercised whether the backing provider is mock or real.

## Consequences
- The gateway is fully runnable, load-testable, and chaos-testable with zero external dependencies or API cost.
- Benchmark numbers in this repo reflect gateway overhead (auth, guardrails, cache, routing, audit publish) plus simulated provider latency, not a specific real model's latency — the README's benchmark section says so explicitly, since conflating the two would misrepresent what was measured.
- Swapping in a second real provider (Anthropic, a local model server) is adding one more `ModelProvider` implementation and a `RoutingConfig` entry — the interface boundary was designed for that.

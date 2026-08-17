# ADR-0003: Feature-hashing embeddings for the semantic cache, not a learned model

## Status
Accepted

## Context
The spec calls for a semantic (embedding-similarity) cache with a measured hit rate, latency delta, and token/cost savings. A real embedding model (OpenAI embeddings, a local sentence-transformer) is the "correct" long-term choice, but it adds a network call or a model-serving dependency to every cache lookup and, for a demo/benchmark environment without a guaranteed API key, would make the cache silently no-op.

## Decision
v1 uses the hashing trick: tokenize the prompt, hash each token into a fixed 128-dimension bucket, L2-normalize, and use cosine similarity (`HashingEmbeddingProvider`). This is a real, well-known technique (the same idea behind Vowpal Wabbit-style feature hashing) — not a placeholder — and it is intentionally swappable: `EmbeddingProvider` is an interface, and `SemanticCacheService` depends only on that interface.

## Consequences
- Cache hits reliably catch near-duplicate prompts (see `HashingEmbeddingProviderTest`), which is most of the practical value for this traffic pattern, at zero latency/cost overhead per lookup.
- It will not catch semantically-similar-but-lexically-different prompts ("What's 2+2" vs "please add two and two") the way a trained embedding model would. That gap is the honest cost of the v1 scoping decision.
- Similarity search is a linear scan over each model's cached entries in Redis (see `SemanticCacheService`), which is fine at this request volume. A vector DB or `pgvector` index is the documented v2 path once entry counts justify it.
- Swapping in a real embedding model later is a new `EmbeddingProvider` implementation; nothing else in the cache layer changes.

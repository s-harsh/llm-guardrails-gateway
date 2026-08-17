package com.harshvardhan.gateway.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis-backed semantic cache, scoped per model. Similarity search is a
 * linear scan over that model's cached entries (bounded set, see
 * gateway.cache TTL) rather than an ANN index — appropriate for the request
 * volume this gateway is built for; a vector DB / pgvector index is the
 * documented v2 path once entry counts justify it (ADR-0003).
 */
@Service
public class SemanticCacheService {

    private static final Logger log = LoggerFactory.getLogger(SemanticCacheService.class);

    private final StringRedisTemplate redisTemplate;
    private final EmbeddingProvider embeddingProvider;
    private final ObjectMapper objectMapper;

    @Value("${gateway.cache.similarity-threshold:0.92}")
    private double similarityThreshold;

    @Value("${gateway.cache.ttl-seconds:600}")
    private long ttlSeconds;

    public SemanticCacheService(StringRedisTemplate redisTemplate, EmbeddingProvider embeddingProvider, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.embeddingProvider = embeddingProvider;
        this.objectMapper = objectMapper;
    }

    public Optional<CachedEntry> lookup(String model, String prompt) {
        String redisKey = cacheKey(model);
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(redisKey);
        if (entries.isEmpty()) {
            return Optional.empty();
        }

        float[] queryEmbedding = embeddingProvider.embed(prompt);

        CachedEntry best = null;
        double bestScore = -1;
        for (Map.Entry<Object, Object> e : entries.entrySet()) {
            CachedEntry entry = deserialize((String) e.getValue());
            if (entry == null) {
                continue;
            }
            if (entry.isExpired()) {
                redisTemplate.opsForHash().delete(redisKey, e.getKey());
                continue;
            }
            double score = HashingEmbeddingProvider.cosineSimilarity(queryEmbedding, entry.embedding());
            if (score > bestScore) {
                bestScore = score;
                best = entry;
            }
        }

        if (best != null && bestScore >= similarityThreshold) {
            log.debug("Semantic cache hit for model={} score={}", model, bestScore);
            return Optional.of(best);
        }
        return Optional.empty();
    }

    public void store(String model, String prompt, String completion, int promptTokens, int completionTokens) {
        float[] embedding = embeddingProvider.embed(prompt);
        long expiresAt = System.currentTimeMillis() + ttlSeconds * 1000;
        CachedEntry entry = new CachedEntry(embedding, completion, promptTokens, completionTokens, expiresAt);

        String redisKey = cacheKey(model);
        String entryId = UUID.randomUUID().toString();
        redisTemplate.opsForHash().put(redisKey, entryId, serialize(entry));
        redisTemplate.expire(redisKey, java.time.Duration.ofSeconds(ttlSeconds));
    }

    private String cacheKey(String model) {
        return "semcache:%s".formatted(model);
    }

    private String serialize(CachedEntry entry) {
        try {
            return objectMapper.writeValueAsString(entry);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize cache entry", e);
        }
    }

    private CachedEntry deserialize(String json) {
        try {
            return objectMapper.readValue(json, CachedEntry.class);
        } catch (Exception e) {
            log.warn("Dropping unreadable cache entry: {}", e.toString());
            return null;
        }
    }
}

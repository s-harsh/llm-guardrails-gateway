package com.harshvardhan.gateway.cache;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * v1 embedding: the feature-hashing trick (bag-of-words hashed into a fixed-
 * size vector, L2-normalized), not a learned embedding model. It's cheap,
 * dependency-free, and good enough to catch near-duplicate prompts, which is
 * most of the cache-hit value for this traffic pattern. A real embedding
 * model (OpenAI embeddings, a local sentence-transformer) is a drop-in swap
 * behind {@link EmbeddingProvider} — see ADR-0003.
 */
@Component
public class HashingEmbeddingProvider implements EmbeddingProvider {

    private static final int DIMENSIONS = 128;
    private static final Pattern TOKEN_SPLIT = Pattern.compile("[^a-z0-9]+");

    @Override
    public float[] embed(String text) {
        float[] vector = new float[DIMENSIONS];
        String[] tokens = TOKEN_SPLIT.split(text.toLowerCase());

        for (String token : tokens) {
            if (token.isBlank()) {
                continue;
            }
            int bucket = Math.floorMod(token.hashCode(), DIMENSIONS);
            vector[bucket] += 1f;
        }

        normalize(vector);
        return vector;
    }

    private void normalize(float[] vector) {
        double sumSquares = 0;
        for (float v : vector) {
            sumSquares += v * v;
        }
        double norm = Math.sqrt(sumSquares);
        if (norm == 0) {
            return;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) (vector[i] / norm);
        }
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot; // both vectors are already L2-normalized, so dot product == cosine similarity
    }
}

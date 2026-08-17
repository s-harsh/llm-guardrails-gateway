package com.harshvardhan.gateway.cache;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HashingEmbeddingProviderTest {

    private final HashingEmbeddingProvider provider = new HashingEmbeddingProvider();

    @Test
    void nearDuplicatePromptsScoreHighSimilarity() {
        float[] a = provider.embed("Summarize the quarterly revenue report");
        float[] b = provider.embed("Summarize the quarterly revenue report please");

        double similarity = HashingEmbeddingProvider.cosineSimilarity(a, b);
        assertThat(similarity).isGreaterThan(0.85);
    }

    @Test
    void unrelatedPromptsScoreLowSimilarity() {
        float[] a = provider.embed("Summarize the quarterly revenue report");
        float[] b = provider.embed("Write a haiku about the ocean at sunset");

        double similarity = HashingEmbeddingProvider.cosineSimilarity(a, b);
        assertThat(similarity).isLessThan(0.5);
    }

    @Test
    void identicalPromptsScorePerfectSimilarity() {
        float[] a = provider.embed("Explain circuit breakers");
        float[] b = provider.embed("Explain circuit breakers");

        assertThat(HashingEmbeddingProvider.cosineSimilarity(a, b)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(0.0001));
    }
}

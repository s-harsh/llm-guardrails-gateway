package com.harshvardhan.gateway.guardrails.input;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PiiDetectorTest {

    private final PiiDetector detector = new PiiDetector();

    @Test
    void blocksEmailAddresses() {
        assertThat(detector.scan("Contact me at jane.doe@example.com please").blocked()).isTrue();
    }

    @Test
    void blocksSsnPattern() {
        assertThat(detector.scan("My SSN is 123-45-6789").blocked()).isTrue();
    }

    @Test
    void allowsTextWithoutPii() {
        assertThat(detector.scan("Explain how B-trees work in a database index").blocked()).isFalse();
    }
}

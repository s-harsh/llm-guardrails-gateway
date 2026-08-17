package com.harshvardhan.gateway.dto;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(
        @NotBlank String model,
        @NotBlank String prompt,
        Integer maxTokens
) {
}

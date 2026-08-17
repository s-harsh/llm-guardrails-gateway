package com.harshvardhan.gateway.dto;

public record ErrorResponse(
        String error,
        String reason
) {
}

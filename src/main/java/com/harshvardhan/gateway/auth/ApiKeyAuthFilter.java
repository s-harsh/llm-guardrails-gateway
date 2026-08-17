package com.harshvardhan.gateway.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harshvardhan.gateway.dto.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

public class ApiKeyAuthFilter extends OncePerRequestFilter {

    private final ApiKeyService apiKeyService;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthFilter(ApiKeyService apiKeyService, ObjectMapper objectMapper) {
        this.apiKeyService = apiKeyService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String keyId = request.getHeader("X-Api-Key-Id");
        String secret = request.getHeader("X-Api-Key-Secret");

        if (keyId == null || secret == null) {
            reject(response, "missing_api_key", "X-Api-Key-Id and X-Api-Key-Secret headers are required");
            return;
        }

        Optional<AuthPrincipal> principal = apiKeyService.authenticate(keyId, secret);
        if (principal.isEmpty()) {
            reject(response, "invalid_api_key", "API key/secret did not match an active key");
            return;
        }

        try {
            AuthContext.set(principal.get());
            chain.doFilter(request, response);
        } finally {
            AuthContext.clear();
        }
    }

    private void reject(HttpServletResponse response, String error, String reason) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(new ErrorResponse(error, reason)));
    }
}

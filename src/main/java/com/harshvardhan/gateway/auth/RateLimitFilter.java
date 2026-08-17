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

/** Runs after {@link ApiKeyAuthFilter}, so AuthContext is already populated. */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimiter rateLimiter, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String keyId = AuthContext.get().keyId();
        if (!rateLimiter.tryConsume(keyId)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(
                    new ErrorResponse("rate_limited", "Request rate exceeded the configured token bucket for this API key")));
            return;
        }

        chain.doFilter(request, response);
    }
}

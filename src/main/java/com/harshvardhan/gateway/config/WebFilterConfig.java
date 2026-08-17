package com.harshvardhan.gateway.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harshvardhan.gateway.auth.ApiKeyAuthFilter;
import com.harshvardhan.gateway.auth.ApiKeyService;
import com.harshvardhan.gateway.auth.RateLimitFilter;
import com.harshvardhan.gateway.auth.RateLimiter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WebFilterConfig {

    @Bean
    public FilterRegistrationBean<ApiKeyAuthFilter> apiKeyAuthFilter(
            ApiKeyService apiKeyService, ObjectMapper objectMapper) {
        FilterRegistrationBean<ApiKeyAuthFilter> registration =
                new FilterRegistrationBean<>(new ApiKeyAuthFilter(apiKeyService, objectMapper));
        registration.addUrlPatterns("/v1/*");
        registration.setOrder(1);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilter(
            RateLimiter rateLimiter, ObjectMapper objectMapper) {
        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(new RateLimitFilter(rateLimiter, objectMapper));
        registration.addUrlPatterns("/v1/*");
        registration.setOrder(2);
        return registration;
    }
}

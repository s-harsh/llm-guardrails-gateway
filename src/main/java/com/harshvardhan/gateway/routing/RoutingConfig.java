package com.harshvardhan.gateway.routing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
public class RoutingConfig {

    @Bean
    public List<ModelProvider> modelProviders(
            @Value("${gateway.openai.api-key:}") String openAiApiKey,
            @Value("${gateway.openai.model:gpt-4o-mini}") String openAiModel
    ) {
        List<ModelProvider> providers = new ArrayList<>();

        // Always available so the gateway is runnable/load-testable/chaos-testable
        // with zero external dependencies or paid API keys.
        providers.add(new MockModelProvider("mock-primary", 60, 40));
        providers.add(new MockModelProvider("mock-secondary", 120, 60));

        if (openAiApiKey != null && !openAiApiKey.isBlank()) {
            providers.add(new OpenAiModelProvider(openAiApiKey, openAiModel));
        }

        return providers;
    }
}

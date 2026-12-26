package com.example.assistant.config;

import com.example.assistant.observability.LlmUsageAdvisor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LlmPricingProperties.class)
public class ChatClientConfig {
    private static final String SYSTEM_PROMPT = """
            You are a reliable backend engineering assistant.
            Answer clearly and concisely. If you are uncertain, say so.
            Never invent application-specific facts or operational data.
            """;

    @Bean
    ChatClient chatClient(ChatClient.Builder builder, LlmPricingProperties pricing) {
        return builder.defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(new LlmUsageAdvisor(pricing))
                .build();
    }
}

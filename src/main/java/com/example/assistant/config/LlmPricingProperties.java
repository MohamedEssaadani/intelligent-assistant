package com.example.assistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.Map;

/** USD price per million tokens, keyed by model id. */
@ConfigurationProperties("assistant.llm")
public record LlmPricingProperties(Map<String, Price> pricing) {

    public LlmPricingProperties {
        pricing = pricing == null ? Map.of() : Map.copyOf(pricing);
    }

    public record Price(BigDecimal inputPerMillion, BigDecimal outputPerMillion) {
    }
}

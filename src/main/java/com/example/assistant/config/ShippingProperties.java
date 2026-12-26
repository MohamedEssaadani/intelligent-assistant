package com.example.assistant.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.math.BigDecimal;

/** Shipping rates in EUR, bound from {@code assistant.shipping.*}. */
@ConfigurationProperties(prefix = "assistant.shipping")
public record ShippingProperties(
        @DefaultValue("5.00") BigDecimal domesticBase,
        @DefaultValue("1.00") BigDecimal domesticPerKg,
        @DefaultValue("15.00") BigDecimal internationalBase,
        @DefaultValue("4.00") BigDecimal internationalPerKg,
        @DefaultValue("1000") BigDecimal maxWeightKg) {
}

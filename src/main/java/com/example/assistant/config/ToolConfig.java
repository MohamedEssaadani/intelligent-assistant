package com.example.assistant.config;

import com.example.assistant.domain.OrderLookup;
import com.example.assistant.domain.ShippingCostCalculator;
import com.example.assistant.domain.ShippingZone;
import com.example.assistant.tool.AssistantTools;
import com.example.assistant.tool.OrderStatusTool;
import com.example.assistant.tool.ShippingCostTool;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

/** The only place that decides which tools the model may call. */
@Configuration
@EnableConfigurationProperties(ShippingProperties.class)
public class ToolConfig {

    @Bean
    ShippingCostCalculator shippingCostCalculator(ShippingProperties rates) {
        return new ShippingCostCalculator(Map.of(
                ShippingZone.DOMESTIC,
                new ShippingCostCalculator.Rate(rates.domesticBase(), rates.domesticPerKg()),
                ShippingZone.INTERNATIONAL,
                new ShippingCostCalculator.Rate(rates.internationalBase(), rates.internationalPerKg())),
                rates.maxWeightKg());
    }

    @Bean
    AssistantTools assistantTools(ShippingCostCalculator calculator) {
        return new AssistantTools(List.of(new OrderStatusTool(new OrderLookup()), new ShippingCostTool(calculator)));
    }
}

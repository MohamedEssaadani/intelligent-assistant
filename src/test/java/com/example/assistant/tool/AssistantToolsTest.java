package com.example.assistant.tool;

import com.example.assistant.domain.OrderLookup;
import com.example.assistant.domain.ShippingCostCalculator;
import com.example.assistant.domain.ShippingZone;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.ai.support.ToolCallbacks;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AssistantToolsTest {
    private final OrderStatusTool orderTool = new OrderStatusTool(new OrderLookup());
    private final ShippingCostTool shippingTool = new ShippingCostTool(new ShippingCostCalculator(Map.of(
            ShippingZone.DOMESTIC, new ShippingCostCalculator.Rate(new BigDecimal("5.00"), BigDecimal.ONE)),
            new BigDecimal("1000")));

    @Test
    void exposesExactlyTheTwoToolNames() {
        assertThat(Arrays.stream(ToolCallbacks.from(orderTool, shippingTool))
                .map(callback -> callback.getToolDefinition().name()))
                .containsExactlyInAnyOrder("getOrderStatus", "calculateShippingCost");
    }

    @Test
    void orderToolReturnsStatusOrAControlledError() {
        assertThat(orderTool.getOrderStatus("ORD-1001"))
                .isEqualTo(new OrderStatusTool.Result("ORD-1001", "SHIPPED", "2026-11-25", null));
        assertThat(orderTool.getOrderStatus("ORD-9999").error()).isEqualTo("ORDER_NOT_FOUND");
        assertThat(orderTool.getOrderStatus("<script>")).isEqualTo(
                new OrderStatusTool.Result(null, null, null, "INVALID_ORDER_ID"));
    }

    @Test
    void shippingToolReturnsTheAmount() {
        assertThat(shippingTool.calculateShippingCost("2.5", "domestic"))
                .isEqualTo(new ShippingCostTool.Result(new BigDecimal("7.50"), "EUR", null));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "heavy, DOMESTIC,      INVALID_WEIGHT",
            "null,  DOMESTIC,      INVALID_WEIGHT",
            "-2,    DOMESTIC,      INVALID_WEIGHT",
            "2,     MOON,          UNSUPPORTED_ZONE",
            "2,     null,          UNSUPPORTED_ZONE",
            "2,     INTERNATIONAL, UNSUPPORTED_ZONE"
    })
    void shippingToolReturnsControlledErrors(String weight, String zone, String expected) {
        assertThat(shippingTool.calculateShippingCost(weight, zone).error()).isEqualTo(expected);
    }
}

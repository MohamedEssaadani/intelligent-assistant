package com.example.assistant.tool;

import com.example.assistant.domain.ShippingCostCalculator;
import com.example.assistant.domain.ShippingZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;
import java.util.Locale;

/**
 * Model-facing adapter. Arguments are strings so that a bad value from the model becomes a
 * controlled error instead of a conversion exception.
 */
public class ShippingCostTool {
    private static final Logger log = LoggerFactory.getLogger(ShippingCostTool.class);

    public record Result(BigDecimal amount, String currency, String error) {
    }

    private final ShippingCostCalculator calculator;

    public ShippingCostTool(ShippingCostCalculator calculator) {
        this.calculator = calculator;
    }

    @Tool(name = "calculateShippingCost", description = "Calculate the shipping cost of a parcel. "
            + "Use only when the user asks what shipping costs.")
    public Result calculateShippingCost(
            @ToolParam(description = "Parcel weight in kilograms, for example 2.5") String weightKg,
            @ToolParam(description = "DOMESTIC or INTERNATIONAL") String destinationZone) {
        BigDecimal weight;
        try {
            weight = new BigDecimal(weightKg.trim());
        } catch (NullPointerException | NumberFormatException exception) {
            return outcome(failure("INVALID_WEIGHT"));
        }
        ShippingZone zone;
        try {
            zone = ShippingZone.valueOf(destinationZone.trim().toUpperCase(Locale.ROOT));
        } catch (NullPointerException | IllegalArgumentException exception) {
            return outcome(failure("UNSUPPORTED_ZONE"));
        }
        try {
            return outcome(new Result(calculator.calculate(weight, zone), ShippingCostCalculator.CURRENCY, null));
        } catch (IllegalArgumentException exception) {
            return outcome(failure("unsupported zone".equals(exception.getMessage())
                    ? "UNSUPPORTED_ZONE" : "INVALID_WEIGHT"));
        }
    }

    private static Result failure(String error) {
        return new Result(null, null, error);
    }

    private static Result outcome(Result result) {
        log.info("tool=calculateShippingCost outcome={}", result.error() == null ? "OK" : result.error());
        return result;
    }
}

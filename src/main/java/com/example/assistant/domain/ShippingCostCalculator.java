package com.example.assistant.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/** Shipping price rule: base cost plus cost per kilogram, rounded to 2 decimals (HALF_UP). */
public class ShippingCostCalculator {
    public static final String CURRENCY = "EUR";

    /** Price of one zone. */
    public record Rate(BigDecimal base, BigDecimal perKg) {
    }

    private final Map<ShippingZone, Rate> rates;
    private final BigDecimal maxWeightKg;

    public ShippingCostCalculator(Map<ShippingZone, Rate> rates, BigDecimal maxWeightKg) {
        this.rates = Map.copyOf(rates);
        this.maxWeightKg = maxWeightKg;
    }

    public BigDecimal calculate(BigDecimal weightKg, ShippingZone zone) {
        if (weightKg == null || weightKg.signum() <= 0 || weightKg.compareTo(maxWeightKg) > 0) {
            throw new IllegalArgumentException("weight must be above 0 and at most " + maxWeightKg + " kg");
        }
        Rate rate = zone == null ? null : rates.get(zone);
        if (rate == null) {
            throw new IllegalArgumentException("unsupported zone");
        }
        return rate.base().add(rate.perKg().multiply(weightKg)).setScale(2, RoundingMode.HALF_UP);
    }
}

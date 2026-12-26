package com.example.assistant.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShippingCostCalculatorTest {
    private final ShippingCostCalculator calculator = new ShippingCostCalculator(Map.of(
            ShippingZone.DOMESTIC, new ShippingCostCalculator.Rate(new BigDecimal("5.00"), new BigDecimal("1.00")),
            ShippingZone.INTERNATIONAL,
            new ShippingCostCalculator.Rate(new BigDecimal("15.00"), new BigDecimal("4.00"))),
            new BigDecimal("1000"));

    @ParameterizedTest
    @CsvSource({
            "2.5,   DOMESTIC,      7.50",
            "2.5,   INTERNATIONAL, 25.00",
            "0.005, DOMESTIC,      5.01",
            "0.004, DOMESTIC,      5.00",
            "1000,  DOMESTIC,      1005.00"
    })
    void addsBaseAndWeightAndRoundsHalfUp(BigDecimal weight, ShippingZone zone, String expected) {
        assertThat(calculator.calculate(weight, zone)).isEqualTo(new BigDecimal(expected));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1000.001"})
    void rejectsWeightsOutsideTheAllowedRange(String weight) {
        assertThatThrownBy(() -> calculator.calculate(new BigDecimal(weight), ShippingZone.DOMESTIC))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMissingWeightOrZone() {
        assertThatThrownBy(() -> calculator.calculate(null, ShippingZone.DOMESTIC))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> calculator.calculate(BigDecimal.ONE, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

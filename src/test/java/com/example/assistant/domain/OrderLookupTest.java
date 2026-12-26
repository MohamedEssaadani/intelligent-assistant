package com.example.assistant.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class OrderLookupTest {
    private final OrderLookup lookup = new OrderLookup();

    @Test
    void findsAKnownOrder() {
        assertThat(lookup.find("ORD-1001"))
                .contains(new Order("ORD-1001", OrderStatus.SHIPPED, LocalDate.of(2026, 11, 25)));
    }

    @Test
    void returnsNothingForAnUnknownOrder() {
        assertThat(lookup.find("ORD-9999")).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "ord-1001", "ORD-1001; DROP TABLE", "A123456789012345678901234567890123"})
    void rejectsMalformedIds(String orderId) {
        assertThat(lookup.isValidId(orderId)).isFalse();
        assertThat(lookup.find(orderId)).isEmpty();
    }
}

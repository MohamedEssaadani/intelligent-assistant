package com.example.assistant.domain;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Read-only order lookup over fixed in-memory sample orders. */
public class OrderLookup {
    private static final Pattern ORDER_ID = Pattern.compile("[A-Z0-9-]{1,32}");

    private static final Map<String, Order> ORDERS = Map.of(
            "ORD-1001", new Order("ORD-1001", OrderStatus.SHIPPED, LocalDate.of(2026, 11, 25)),
            "ORD-1002", new Order("ORD-1002", OrderStatus.PROCESSING, LocalDate.of(2026, 12, 3)),
            "ORD-1003", new Order("ORD-1003", OrderStatus.DELIVERED, LocalDate.of(2026, 11, 10)));

    public boolean isValidId(String orderId) {
        return orderId != null && ORDER_ID.matcher(orderId).matches();
    }

    public Optional<Order> find(String orderId) {
        return isValidId(orderId) ? Optional.ofNullable(ORDERS.get(orderId)) : Optional.empty();
    }
}

package com.example.assistant.domain;

import java.time.LocalDate;

public record Order(String orderId, OrderStatus status, LocalDate estimatedDeliveryDate) {
}

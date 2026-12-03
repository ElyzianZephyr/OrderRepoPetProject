package com.example.orderservice.dto;

import java.time.Instant;
import java.util.UUID;

public record PaymentEvent(
        UUID eventId,
        UUID orderId,
        PaymentEventStatus status,
        Instant occurredAt
) {
}

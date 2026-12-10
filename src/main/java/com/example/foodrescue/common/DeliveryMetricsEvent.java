package com.example.foodrescue.common;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DeliveryMetricsEvent(
        UUID eventId, UUID lotId, UUID donorOrgId, UUID volunteerId,
        UUID recipientOrgId, LotStatus status,
        BigDecimal declaredWeightKg, BigDecimal pickupWeightKg,
        BigDecimal receivedWeightKg,
        Instant pickedUpAt, Instant deliveredAt, Instant confirmedAt,
        boolean latePickup) {
}

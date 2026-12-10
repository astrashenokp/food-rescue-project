package com.example.foodrescue.common;

import java.time.Instant;
import java.util.UUID;

public record ReservationExpiredEvent(
        UUID eventId, UUID lotId, UUID volunteerId,
        Instant reservedUntil, Instant occurredAt) {
}

package com.example.foodrescue.common;

import java.time.Instant;
import java.util.UUID;

public record LotStatusChangedEvent(
        UUID eventId, UUID lotId, UUID donorOrgId, UUID volunteerId,
        LotStatus fromStatus, LotStatus toStatus,
        UUID changedByUserId, Instant changedAt) {
}

package com.example.foodrescue.common;

import java.time.Instant;
import java.util.UUID;

public record LotStatusHistoryEntry(
        Long id,
        LotStatus fromStatus,
        LotStatus toStatus,
        Instant changedAt,
        UUID changedByUserId,
        String comment) {
}

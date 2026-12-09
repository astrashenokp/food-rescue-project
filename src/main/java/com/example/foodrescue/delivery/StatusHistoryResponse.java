package com.example.foodrescue.delivery;

import com.example.foodrescue.common.LotStatus;
import java.time.Instant;
import java.util.UUID;

public record StatusHistoryResponse(
        LotStatus fromStatus,
        LotStatus toStatus,
        Instant changedAt,
        String comment,
        UUID changedByUserId) {
    public StatusHistoryResponse(
            LotStatus fromStatus, LotStatus toStatus, Instant changedAt, String comment) {
        this(fromStatus, toStatus, changedAt, comment, null);
    }
}

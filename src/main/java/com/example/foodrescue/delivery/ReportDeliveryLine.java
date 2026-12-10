package com.example.foodrescue.delivery;

import com.example.foodrescue.common.LotStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ReportDeliveryLine(
        UUID lotId,
        UUID volunteerId,
        UUID donorOrgId,
        UUID recipientOrgId,
        LotStatus status,
        Instant pickedUpAt,
        Instant deliveredAt,
        Instant confirmedAt,
        BigDecimal receivedWeightKg,
        Long transitSeconds,
        Long acceptanceSeconds) {
}

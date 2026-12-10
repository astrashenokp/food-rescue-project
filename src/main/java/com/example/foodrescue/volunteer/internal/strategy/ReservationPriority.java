package com.example.foodrescue.volunteer.internal.strategy;

import com.example.foodrescue.common.FoodLot;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

final class ReservationPriority {

    private static final BigDecimal BIG_LOT_THRESHOLD_KG = BigDecimal.valueOf(20);
    private static final Duration EARLY_ACCESS_WINDOW = Duration.ofMinutes(10);

    private ReservationPriority() {
    }

    static boolean isReservedForTrusted(FoodLot lot, Instant now) {
        Instant availableAt = lot.getDestinationAssignedAt() != null
                ? lot.getDestinationAssignedAt() : lot.getPublishedAt();
        return lot.getTotalWeightKg().compareTo(BIG_LOT_THRESHOLD_KG) >= 0
                && availableAt != null && now.isBefore(availableAt.plus(EARLY_ACCESS_WINDOW));
    }
}

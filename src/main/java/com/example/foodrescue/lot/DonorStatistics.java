package com.example.foodrescue.lot;

import java.math.BigDecimal;
import java.util.UUID;

public record DonorStatistics(
        UUID donorOrgId,
        long totalLots,
        long cancelledLots,
        long expiredLots,
        long expiredAfterReservation,
        long confirmedDeliveries,
        long disputedDeliveries,
        long totalComplaints,
        long confirmedComplaints,
        long measuredHandovers,
        BigDecimal averageWeightDeviationPercent,
        boolean premoderationRequired) {
}

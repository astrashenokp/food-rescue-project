package com.example.foodrescue.delivery;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyReportData(
        long confirmedCount,
        BigDecimal receivedWeightKg,
        long disputedCount,
        long failedCount,
        Long averageAcceptanceSeconds,
        long onTimeTransitCount,
        long lateTransitCount,
        long cohortCount,
        long cancelledCount,
        BigDecimal cancellationPercent,
        boolean cohortHistoryComplete,
        boolean incidentHistoryComplete,
        boolean deliveryHistoryComplete,
        List<CriticalVolunteer> criticalVolunteers,
        List<ReportDeliveryLine> deliveries) {
    public MonthlyReportData {
        criticalVolunteers = List.copyOf(criticalVolunteers);
        deliveries = List.copyOf(deliveries);
    }
}

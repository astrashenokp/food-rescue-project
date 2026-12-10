package com.example.foodrescue.delivery;

import java.time.Instant;
import java.util.UUID;

public record MonthlyReportResponse(
        UUID id,
        String period,
        UUID organizationId,
        ReportType reportType,
        Instant generatedAt,
        MonthlyReportData data) {
}

package com.example.foodrescue.delivery;

import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;

public interface DeliveryReportService {
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    List<MonthlyReportResponse> findReports(String period);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    MonthlyReportResponse getReport(UUID id);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    byte[] exportCsv(UUID id);

    @PreAuthorize("hasRole('ADMIN')")
    ReportGenerationResponse generate(String period);

    @PreAuthorize("hasAnyRole('COORDINATOR','ADMIN')")
    FundStatistics fundStatistics();
}

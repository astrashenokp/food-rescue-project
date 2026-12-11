package com.example.foodrescue.delivery;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.UUID;

public interface DeliveryReportService {
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    List<MonthlyReportResponse> findReports(String period);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    List<MonthlyReportResponse> previewReports(String period);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    MonthlyReportResponse previewReport(String period, ReportType type, UUID organizationId);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    MonthlyReportResponse getReport(UUID id);

    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    byte[] exportCsv(UUID id);

    @PreAuthorize("hasRole('ADMIN')")
    ReportGenerationResponse generate(String period);

    @PreAuthorize("hasAnyRole('COORDINATOR','ADMIN')")
    FundStatistics fundStatistics();
}

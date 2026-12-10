package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.delivery.ReportType;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MonthlyReportRepository extends JpaRepository<MonthlyReport, UUID> {
  List<MonthlyReport> findByPeriodOrderByReportTypeAscOrganizationIdAsc(String period);

  List<MonthlyReport> findByPeriodAndOrganizationIdAndReportType(
      String period, UUID organizationId, ReportType type);

  boolean existsByPeriodAndOrganizationIdAndReportType(
      String period, UUID organizationId, ReportType type);
}

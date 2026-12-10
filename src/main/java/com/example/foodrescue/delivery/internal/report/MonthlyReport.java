package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.delivery.ReportType;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "monthly_reports",
        uniqueConstraints =
        @UniqueConstraint(
                name = "uk_report_period_scope",
                columnNames = {"period", "organization_id", "report_type"}))
public class MonthlyReport {
    @Id
    private UUID id;

    @Column(nullable = false, length = 7)
    private String period;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_type", nullable = false, length = 10)
    private ReportType reportType;

    @Column(nullable = false)
    private Instant generatedAt;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    protected MonthlyReport() {
    }

    public MonthlyReport(String period, ReportScope scope, Instant generatedAt, String payload) {
        this.id = UUID.randomUUID();
        this.period = period;
        this.organizationId = scope.organizationId();
        this.reportType = scope.type();
        this.generatedAt = generatedAt;
        this.payload = payload;
    }

    public UUID getId() {
        return id;
    }

    public String getPeriod() {
        return period;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public ReportType getReportType() {
        return reportType;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public String getPayload() {
        return payload;
    }
}

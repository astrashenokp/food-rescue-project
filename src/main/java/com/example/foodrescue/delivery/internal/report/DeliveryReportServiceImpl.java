package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.NotFoundException;
import com.example.foodrescue.common.BusinessRuleException;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import com.example.foodrescue.delivery.*;
import com.example.foodrescue.delivery.internal.Delivery;
import com.example.foodrescue.delivery.internal.DeliveryAccess;
import com.example.foodrescue.delivery.internal.DeliveryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class DeliveryReportServiceImpl implements DeliveryReportService {
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_DONOR = "DONOR";
    private static final String ROLE_COORDINATOR = "COORDINATOR";

    private final MonthlyReportRepository repository;
    private final MonthlyReportLauncher launcher;
    private final ObjectMapper mapper;
    private final DeliveryAccess access;
    private final DeliveryRepository deliveries;
    private final MonthlyReportAggregator aggregator;
    private final Clock clock;

    public DeliveryReportServiceImpl(
            MonthlyReportRepository repository,
            MonthlyReportLauncher launcher,
            ObjectMapper mapper,
            DeliveryAccess access,
            DeliveryRepository deliveries,
            MonthlyReportAggregator aggregator,
            Clock clock) {
        this.repository = repository;
        this.launcher = launcher;
        this.mapper = mapper;
        this.access = access;
        this.deliveries = deliveries;
        this.aggregator = aggregator;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyReportResponse> findReports(String period) {
        launcher.validate(period);
        if (access.hasRole(ROLE_ADMIN))
            return repository.findByPeriodOrderByReportTypeAscOrganizationIdAsc(period).stream()
                    .map(this::response)
                    .toList();
        access.require(
                access.profileId() != null && (access.hasRole(ROLE_DONOR) || access.hasRole(ROLE_COORDINATOR)));
        ReportType type = access.hasRole(ROLE_DONOR) ? ReportType.DONOR : ReportType.FUND;
        return repository
                .findByPeriodAndOrganizationIdAndReportType(period, access.profileId(), type)
                .stream()
                .map(this::response)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonthlyReportResponse> previewReports(String period) {
        Instant asOf = clock.instant();
        YearMonth month = currentPreviewMonth(period, asOf);
        return previewScopes().stream().map(scope -> preview(month, scope, asOf)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public MonthlyReportResponse previewReport(String period, ReportType type, UUID organizationId) {
        Instant asOf = clock.instant();
        YearMonth month = currentPreviewMonth(period, asOf);
        ReportScope scope = new ReportScope(organizationId, type);
        if (!previewScopes().contains(scope)) {
            throw new NotFoundException("Звіт не знайдено");
        }
        return preview(month, scope, asOf);
    }

    private static YearMonth currentPreviewMonth(String period, Instant asOf) {
        YearMonth month = YearMonth.from(asOf.atOffset(ZoneOffset.UTC));
        if (!month.toString().equals(period)) {
            throw new BusinessRuleException("Попередній звіт доступний лише за поточний місяць");
        }
        return month;
    }

    private List<ReportScope> previewScopes() {
        if (access.hasRole(ROLE_ADMIN)) {
            return aggregator.scopes();
        }
        access.require(access.profileId() != null && (access.hasRole(ROLE_DONOR) || access.hasRole(ROLE_COORDINATOR)));
        ReportType type = access.hasRole(ROLE_DONOR) ? ReportType.DONOR : ReportType.FUND;
        return List.of(new ReportScope(access.profileId(), type));
    }

    private MonthlyReportResponse preview(YearMonth month, ReportScope scope, Instant asOf) {
        return new MonthlyReportResponse(null, month.toString(), scope.organizationId(), scope.type(), asOf,
                aggregator.preview(month, scope, asOf));
    }

    @Override
    @Transactional(readOnly = true)
    public MonthlyReportResponse getReport(UUID id) {
        return loadAuthorizedReport(id);
    }

    private MonthlyReportResponse loadAuthorizedReport(UUID id) {
        MonthlyReport report =
                repository.findById(id).orElseThrow(() -> new NotFoundException("Звіт не знайдено"));
        access.require(
                access.hasRole(ROLE_ADMIN)
                        || access.owns(report.getOrganizationId())
                        && (access.hasRole(ROLE_DONOR) && report.getReportType() == ReportType.DONOR
                        || access.hasRole(ROLE_COORDINATOR) && report.getReportType() == ReportType.FUND));
        return response(report);
    }

    @Override
    public ReportGenerationResponse generate(String period) {
        access.require(access.hasRole(ROLE_ADMIN));
        return launcher.generate(period);
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] exportCsv(UUID id) {
        MonthlyReportResponse report = loadAuthorizedReport(id);
        StringBuilder out =
                new StringBuilder(
                        "\uFEFFperiod,type,organization,confirmed,received_kg,disputed,failed,average_acceptance_seconds,cancellation_percent,cohort_history_complete,incident_history_complete,delivery_history_complete\r\n");
        MonthlyReportData d = report.data();
        append(
                out,
                report.period(),
                report.reportType(),
                report.organizationId(),
                d.confirmedCount(),
                d.receivedWeightKg(),
                d.disputedCount(),
                d.failedCount(),
                d.averageAcceptanceSeconds(),
                d.cancellationPercent(),
                d.cohortHistoryComplete(),
                d.incidentHistoryComplete(),
                d.deliveryHistoryComplete());
        out.append("\r\nlot_id,volunteer_id,donor_id,fund_id,status,pickup_utc,delivery_utc,confirmation_utc,received_kg,transit_seconds,acceptance_seconds\r\n");
        for (ReportDeliveryLine l : d.deliveries())
            append(
                    out,
                    l.lotId(),
                    l.volunteerId(),
                    l.donorOrgId(),
                    l.recipientOrgId(),
                    l.status(),
                    l.pickedUpAt(),
                    l.deliveredAt(),
                    l.confirmedAt(),
                    l.receivedWeightKg(),
                    l.transitSeconds(),
                    l.acceptanceSeconds());
        if (report.reportType() == ReportType.ADMIN) {
            out.append("\r\ncritical_volunteer_id,technical_no_shows\r\n");
            for (CriticalVolunteer v : d.criticalVolunteers())
                append(out, v.volunteerId(), v.technicalNoShows());
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional(readOnly = true)
    public FundStatistics fundStatistics() {
        access.require(
                access.hasRole(ROLE_COORDINATOR) && access.profileId() != null || access.hasRole(ROLE_ADMIN));
        List<Delivery> found =
                access.hasRole(ROLE_ADMIN)
                        ? deliveries.findAllWithLotAndPoint()
                        : deliveries.findAllByFund(access.profileId());
        List<Long> times =
                found.stream()
                        .filter(d -> d.getConfirmedAt() != null)
                        .map(d -> MonthlyReportAggregator.seconds(d.getDeliveredAt(), d.getConfirmedAt()))
                        .filter(Objects::nonNull)
                        .toList();
        return new FundStatistics(times.size(), MonthlyReportAggregator.average(times));
    }

    private void append(StringBuilder out, Object... values) {
        out.append(
                        Arrays.stream(values)
                                .map(DeliveryReportServiceImpl::csvCell)
                                .collect(java.util.stream.Collectors.joining(",")))
                .append("\r\n");
    }

    public static String csvCell(Object value) {
        if (value == null) return "\"\"";
        String text = value.toString();
        String stripped = text.stripLeading();
        if (!stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0
                || !text.isEmpty()
                && (text.charAt(0) == '\t' || text.charAt(0) == '\r' || text.charAt(0) == '\n'))
            text = "'" + text;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private MonthlyReportResponse response(MonthlyReport report) {
        return new MonthlyReportResponse(
                report.getId(),
                report.getPeriod(),
                report.getOrganizationId(),
                report.getReportType(),
                report.getGeneratedAt(),
                mapper.readValue(report.getPayload(), MonthlyReportData.class));
    }
}

package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.CriticalVolunteer;
import com.example.foodrescue.delivery.MonthlyReportData;
import com.example.foodrescue.delivery.ReportDeliveryLine;
import com.example.foodrescue.delivery.ReportType;
import com.example.foodrescue.delivery.internal.Delivery;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class MonthlyReportAggregator {
    private final ReportSourceRepository source;
    private final StatusHistoryRecorder history;
    private final MonthlyReportRepository reports;
    private final ReservationIncidentRepository incidents;
    private final org.springframework.jdbc.core.simple.JdbcClient jdbc;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final Duration transitTimeout;

    public MonthlyReportAggregator(
            ReportSourceRepository source,
            StatusHistoryRecorder history,
            MonthlyReportRepository reports,
            ReservationIncidentRepository incidents,
            org.springframework.jdbc.core.simple.JdbcClient jdbc,
            ObjectMapper mapper,
            Clock clock,
            @Value("${foodrescue.scheduling.transit-timeout}") Duration transitTimeout) {
        this.source = source;
        this.history = history;
        this.reports = reports;
        this.incidents = incidents;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.clock = clock;
        this.transitTimeout = transitTimeout;
    }

    @Transactional(readOnly = true)
    public MonthlyReport build(String period, ReportScope scope) {
        if (reports.existsByPeriodAndOrganizationIdAndReportType(
                period, scope.organizationId(), scope.type())) return null;
        YearMonth month = YearMonth.parse(period);
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        MonthlyReportData data = calculate(month, scope, end);
        return new MonthlyReport(period, scope, clock.instant(), mapper.writeValueAsString(data));
    }

    @Transactional(readOnly = true)
    public MonthlyReportData preview(YearMonth month, ReportScope scope, Instant asOf) {
        return calculate(month, scope, asOf);
    }

    @Transactional(readOnly = true)
    public List<ReportScope> scopes() {
        return jdbc.sql("SELECT organization_id, report_type " + MonthlyReportBatchConfiguration.REPORT_SCOPES_FROM
                        + " ORDER BY scope_order, organization_id")
                .query((rs, row) -> new ReportScope(rs.getObject("organization_id", UUID.class),
                        ReportType.valueOf(rs.getString("report_type"))))
                .list();
    }

    private MonthlyReportData calculate(YearMonth month, ReportScope scope, Instant end) {
        Instant start = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        UUID donor = scope.type() == ReportType.DONOR ? scope.organizationId() : null;
        UUID fund = scope.type() == ReportType.FUND ? scope.organizationId() : null;
        List<ReportDeliveryLine> lines =
                source
                        .finished(
                                start,
                                end,
                                donor == null ? ReportScope.GLOBAL : donor,
                                fund == null ? ReportScope.GLOBAL : fund,
                                donor != null,
                                fund != null)
                        .stream()
                        .map(this::line)
                        .toList();
        List<ReportDeliveryLine> confirmedLines = lines.stream()
                .filter(l -> l.status() == LotStatus.CONFIRMED).toList();
        long confirmed = confirmedLines.size();
        BigDecimal weight =
                confirmedLines.stream()
                        .map(ReportDeliveryLine::receivedWeightKg)
                        .filter(Objects::nonNull)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        long disputed = lines.stream().filter(l -> l.status() == LotStatus.DISPUTED).count();
        long failed = lines.stream().filter(l -> l.status() == LotStatus.FAILED).count();
        Long average =
                average(
                        lines.stream()
                                .map(ReportDeliveryLine::acceptanceSeconds)
                                .filter(Objects::nonNull)
                                .toList());
        long onTime =
                lines.stream()
                        .filter(
                                l ->
                                        l.transitSeconds() != null
                                                && !TransitTiming.isLate(l.pickedUpAt(), l.deliveredAt(), transitTimeout))
                        .count();
        long transitCount = lines.stream().filter(l -> l.transitSeconds() != null).count();
        long late = transitCount - onTime;
        Cohort cohort =
                scope.type() == ReportType.FUND ? new Cohort(0, 0, true) : cohort(start, end, donor);
        BigDecimal percent = cancellationPercent(cohort);
        boolean incidentComplete =
                jdbc.sql("SELECT starts_at FROM delivery_incident_coverage WHERE id = 1")
                        .query((rs, row) -> rs.getTimestamp("starts_at").toInstant())
                        .optional()
                        .map(recordedFrom -> !recordedFrom.isAfter(start))
                        .orElse(false);
        List<CriticalVolunteer> critical =
                scope.type() == ReportType.ADMIN
                        ? incidents.criticalBetween(start, end).stream()
                        .map(row -> new CriticalVolunteer((UUID) row[0], ((Number) row[1]).longValue()))
                        .toList()
                        : List.of();
        return new MonthlyReportData(
                confirmed,
                weight,
                disputed,
                failed,
                average,
                onTime,
                late,
                cohort.total(),
                cohort.cancelled(),
                percent,
                cohort.complete(),
                incidentComplete,
                source.legacyFailures(
                        donor == null ? ReportScope.GLOBAL : donor,
                        fund == null ? ReportScope.GLOBAL : fund,
                        donor != null,
                        fund != null)
                        == 0,
                critical,
                lines);
    }

    private Cohort cohort(Instant start, Instant end, UUID donor) {
        long total = 0;
        long cancelled = 0;
        boolean complete = true;
        int page = 0;
        org.springframework.data.domain.Page<FoodLot> lots;
        do {
            lots =
                    source.cohort(
                            start,
                            end,
                            donor == null ? ReportScope.GLOBAL : donor,
                            donor != null,
                            PageRequest.of(page++, 100, Sort.by("id")));
            for (FoodLot lot : lots) {
                total++;
                LotHistoryState state = stateAtMonthEnd(lot, end);
                complete &= state.complete();
                if (state.complete() && state.status() == LotStatus.CANCELLED) cancelled++;
            }
        } while (lots.hasNext());
        return new Cohort(total, cancelled, complete);
    }

    private static BigDecimal cancellationPercent(Cohort cohort) {
        if (!cohort.complete()) return null;
        if (cohort.total() == 0) return BigDecimal.ZERO;
        return BigDecimal.valueOf(cohort.cancelled())
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(cohort.total()), 2, RoundingMode.HALF_UP);
    }

    private LotHistoryState stateAtMonthEnd(FoodLot lot, Instant end) {
        List<LotStatusHistoryEntry> changes =
                history.findByLot(lot.getId()).stream()
                        .filter(
                                h ->
                                        !h.changedAt().isBefore(lot.getCreatedAt())
                                                && h.changedAt().isBefore(end))
                        .sorted(
                                Comparator.comparing(LotStatusHistoryEntry::changedAt)
                                        .thenComparing(h -> h.id() == null ? Long.MIN_VALUE : h.id()))
                        .toList();
        if (changes.isEmpty() || changes.getFirst().fromStatus() != null
                || changes.getFirst().toStatus() != LotStatus.DRAFT) {
            return new LotHistoryState(LotStatus.DRAFT, false);
        }
        LotStatus state = LotStatus.DRAFT;
        for (int i = 1; i < changes.size(); i++) {
            LotStatusHistoryEntry change = changes.get(i);
            if (change.fromStatus() != state) return new LotHistoryState(state, false);
            state = change.toStatus();
        }
        return new LotHistoryState(state, true);
    }

    private record LotHistoryState(LotStatus status, boolean complete) {
    }

    private ReportDeliveryLine line(Delivery d) {
        return new ReportDeliveryLine(
                d.getLot().getId(),
                d.getVolunteerId(),
                d.getLot().getDonorOrgId(),
                d.getDestinationPoint() == null ? null : d.getDestinationPoint().getOrganizationId(),
                d.getLot().getStatus(),
                d.getPickedUpAt(),
                d.getDeliveredAt(),
                d.getConfirmedAt(),
                d.getReceivedWeightKg(),
                seconds(d.getPickedUpAt(), d.getDeliveredAt()),
                seconds(d.getDeliveredAt(), d.getConfirmedAt()));
    }

    public static Long seconds(Instant from, Instant to) {
        return from == null || to == null ? null : Duration.between(from, to).getSeconds();
    }

    public static Long average(List<Long> values) {
        return values.isEmpty()
                ? null
                : (long) values.stream().mapToLong(Long::longValue).average().orElseThrow();
    }

    private record Cohort(long total, long cancelled, boolean complete) {
    }
}

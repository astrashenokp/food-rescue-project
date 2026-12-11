package com.example.foodrescue.delivery;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.internal.Delivery;
import com.example.foodrescue.delivery.internal.DeliveryRepository;
import com.example.foodrescue.delivery.internal.report.*;
import com.example.foodrescue.delivery.internal.report.MonthlyReportBatchConfiguration.ReportScope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Supplementary H2 regression suite. Does not replace the project's PostgreSQL Testcontainers
 * tests.
 */
@SpringBootTest(
        properties = {
                "foodrescue.scheduling.enabled=false",
                "security.jwt.secret=local-integration-secret-at-least-32-characters",
                "spring.datasource.url=jdbc:h2:mem:delivery-finalization;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
                "spring.jpa.show-sql=false",
                "foodrescue.alerts.url=http://127.0.0.1:1/alerts",
                "foodrescue.alerts.timeout=10ms"
        })
@AutoConfigureMockMvc
@Import({
        DeliveryOrganizationTestConfiguration.class,
        com.example.foodrescue.StubChatModelConfiguration.class
})
class DeliveryFinalizationLocalIntegrationTest {
    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    LotRepository lots;
    @Autowired
    DeliveryRepository deliveries;
    @Autowired
    DestinationPointRepository points;
    @Autowired
    MonthlyReportRepository reports;
    @Autowired
    ReservationIncidentRecorder recorder;
    @Autowired
    MonthlyReportLauncher launcher;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    MonthlyReportAggregator aggregator;

    @Autowired
    Clock clock;
    UUID donor, volunteer, point;
    final UUID fund = DeliveryOrganizationTestConfiguration.FUND;

    @BeforeEach
    void setup() {
        donor = UUID.randomUUID();
        volunteer = UUID.randomUUID();
        point = UUID.randomUUID();
        points.save(
                new DestinationPoint(
                        point, fund, "Пункт " + point, "Київ", "09:00-18:00", Set.of(FoodCategory.BAKERY)));
        jdbc.sql("delete from monthly_reports").update();
    }

    DeliveryPrincipal principal(String role, UUID profile) {
        return new DeliveryPrincipal(profile, role, role.toLowerCase() + "-test");
    }

    FoodLot lot(LotStatus status, Instant created) {
        Instant now = clock.instant();
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(donor);
        lot.setTitle("Хліб для доставки");
        lot.setCategory(FoodCategory.BAKERY);
        lot.setTotalWeightKg(BigDecimal.TEN);
        lot.setStorageCondition(StorageCondition.ROOM);
        lot.setPickupAddress("Київ");
        lot.setPickupFrom(now.minusSeconds(60));
        lot.setPickupTo(now.plusSeconds(3600));
        lot.setReservedUntil(now.plusSeconds(1800));
        lot.setReservedByVolunteerId(volunteer);
        lot.setCreatedAt(created);
        lot.setStatus(status);
        lot.assignDestination(point, now);
        return lots.save(lot);
    }

    UUID delivered() throws Exception {
        FoodLot lot = lot(LotStatus.RESERVED, clock.instant());
        UUID id = lot.getId();
        mvc.perform(
                        post("/api/v1/lots/{id}/pickup", id)
                                .with(user(principal("DONOR", donor)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"actualWeightKg\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());
        mvc.perform(
                        post("/api/v1/lots/{id}/delivery", id)
                                .with(user(principal("VOLUNTEER", volunteer)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"destinationPointId\":\"" + point + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());
        return id;
    }

    String code(UUID id) throws Exception {
        String json =
                mvc.perform(
                                get("/api/v1/deliveries/{id}/confirmation-code", id)
                                        .with(user(principal("VOLUNTEER", volunteer))))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Cache-Control", "no-store"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return new tools.jackson.databind.ObjectMapper()
                .readTree(json)
                .get("confirmationCode")
                .asText();
    }

    @Test
    void independentActorsConfirmAndSecretNeverLeaksThroughGeneralResponses() throws Exception {
        UUID id = delivered();
        String code = code(id);
        mvc.perform(get("/api/v1/deliveries/{id}/confirmation-code", id)
                        .with(user(principal("COORDINATOR", fund))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/deliveries/{id}", id).with(user(principal("VOLUNTEER", volunteer))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());
        mvc.perform(
                        post("/api/v1/lots/{id}/confirmation", id)
                                .with(user(principal("VOLUNTEER", volunteer)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"confirmationCode\":\"" + code + "\",\"receivedWeightKg\":10}"))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/api/v1/lots/{id}/confirmation", id)
                                .with(user(principal("COORDINATOR", fund)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"confirmationCode\":\"" + code + "\",\"receivedWeightKg\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.confirmationCode").doesNotExist());
        assertThat(
                jdbc.sql("select status from food_lots where id=:id")
                        .param("id", id)
                        .query(String.class)
                        .single())
                .isEqualTo("CONFIRMED");
        mvc.perform(
                        post("/api/v1/lots/{id}/confirmation", id)
                                .with(user(principal("COORDINATOR", fund)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"confirmationCode\":\"" + code + "\",\"receivedWeightKg\":10}"))
                .andExpect(status().isConflict());
    }

    @Test
    void foreignParticipantsAndNullProfilesAreDeniedIncludingCodeAndHistory() throws Exception {
        UUID id = delivered();
        for (String role : List.of("DONOR", "VOLUNTEER", "COORDINATOR")) {
            mvc.perform(get("/api/v1/deliveries/{id}", id).with(user(principal(role, UUID.randomUUID()))))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/lots/{id}/history", id).with(user(principal(role, null))))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(
                        get("/api/v1/deliveries/{id}/confirmation-code", id)
                                .with(user(principal("COORDINATOR", UUID.randomUUID()))))
                .andExpect(status().isForbidden());
        mvc.perform(
                        get("/api/v1/deliveries/{id}/confirmation-code", id)
                                .with(user(principal("DONOR", donor))))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongDonorAndVolunteerCannotPickup() throws Exception {
        UUID id = lot(LotStatus.RESERVED, clock.instant()).getId();
        for (DeliveryPrincipal actor :
                List.of(principal("DONOR", UUID.randomUUID()), principal("VOLUNTEER", volunteer)))
            mvc.perform(
                            post("/api/v1/lots/{id}/pickup", id)
                                    .with(user(actor))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"actualWeightKg\":10}"))
                    .andExpect(status().isForbidden());
        assertThat(deliveries.findByLotIdWithLot(id)).isEmpty();
    }

    @Test
    void wrongCodesPersistAndLockFifthAttempt() throws Exception {
        UUID id = delivered();
        String correct = code(id);
        String wrong = correct.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++)
            mvc.perform(
                            post("/api/v1/lots/{id}/confirmation", id)
                                    .with(user(principal("COORDINATOR", fund)))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("{\"confirmationCode\":\"" + wrong + "\",\"receivedWeightKg\":10}"))
                    .andExpect(status().isUnprocessableContent());
        assertThat(
                jdbc.sql("select failed_confirmation_attempts from deliveries where lot_id=:id")
                        .param("id", id)
                        .query(Integer.class)
                        .single())
                .isEqualTo(5);
        mvc.perform(
                        post("/api/v1/lots/{id}/confirmation", id)
                                .with(user(principal("COORDINATOR", fund)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"confirmationCode\":\"" + correct + "\",\"receivedWeightKg\":10}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/v1/deliveries/{id}/confirmation-code/reset", id)
                        .with(user(principal("COORDINATOR", fund))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/deliveries/{id}/confirmation-code/reset", id)
                        .with(user("admin-test").roles("ADMIN")))
                .andExpect(status().isNoContent());
        String replacement = code(id);
        mvc.perform(post("/api/v1/lots/{id}/confirmation", id)
                        .with(user(principal("COORDINATOR", fund)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmationCode\":\"" + replacement + "\",\"receivedWeightKg\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotStatus").value("CONFIRMED"));
    }

    @Test
    void weightDifferenceCreatesDispute() throws Exception {
        UUID id = delivered();
        String code = code(id);
        mvc.perform(
                        post("/api/v1/lots/{id}/confirmation", id)
                                .with(user(principal("COORDINATOR", fund)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"confirmationCode\":\"" + code + "\",\"receivedWeightKg\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lotStatus").value("DISPUTED"));
    }

    @Test
    void recipientPointOwnershipAndVerificationCannotBeForged() throws Exception {
        mvc.perform(
                        put("/api/v1/destination-points/{id}", point)
                                .with(user(principal("COORDINATOR", fund)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        """
                                                {"organizationId":"%s","name":"Підміна фонду","address":"Київ","workingHours":"09:00-18:00","acceptedCategories":["BAKERY"]}
                                                """
                                                .formatted(UUID.randomUUID())))
                .andExpect(status().isForbidden());
        mvc.perform(
                        delete("/api/v1/destination-points/{id}", point)
                                .with(user(principal("COORDINATOR", UUID.randomUUID()))))
                .andExpect(status().isForbidden());
        assertThat(points.existsById(point)).isTrue();
    }

    @Test
    void reportsUseHalfOpenMonthAndPersistIdempotentScopeSnapshots() throws Exception {
        String period = "2024-02";
        Instant start = Instant.parse("2024-02-01T00:00:00Z"),
                end = Instant.parse("2024-03-01T00:00:00Z");
        saveFinished(start, LotStatus.CONFIRMED);
        saveFinished(end.minusSeconds(1), LotStatus.DISPUTED);
        saveFinished(end, LotStatus.CONFIRMED);
        String result = launcher.generate(period).status();
        assertThat(result).isEqualTo("COMPLETED");
        long count = reports.count();
        launcher.generate(period);
        assertThat(reports.count()).isEqualTo(count);
        MonthlyReport report =
                reports
                        .findByPeriodAndOrganizationIdAndReportType(period, donor, ReportType.DONOR)
                        .getFirst();
        mvc.perform(get("/api/v1/reports/{id}", report.getId()).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.confirmedCount").value(1))
                .andExpect(jsonPath("$.data.disputedCount").value(1))
                .andExpect(jsonPath("$.data.receivedWeightKg").value(10));
        mvc.perform(
                        get("/api/v1/reports/{id}/csv", report.getId())
                                .with(user(principal("DONOR", UUID.randomUUID()))))
                .andExpect(status().isForbidden());
        mvc.perform(
                        get("/api/v1/reports/{id}/csv", report.getId()).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void absentHistoryIsMarkedUnknownRatherThanReconstructedFromTodaysStatus() throws Exception {
        String period = "2023-04";
        lot(LotStatus.CANCELLED, Instant.parse("2023-04-05T00:00:00Z"));
        saveReport(period, new ReportScope(donor, ReportType.DONOR));
        UUID id =
                reports
                        .findByPeriodAndOrganizationIdAndReportType(period, donor, ReportType.DONOR)
                        .getFirst()
                        .getId();
        mvc.perform(get("/api/v1/reports/{id}", id).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cohortHistoryComplete").value(false))
                .andExpect(jsonPath("$.data.cancellationPercent").doesNotExist())
                .andExpect(jsonPath("$.data.incidentHistoryComplete").value(false));
    }

    @Test
    void incidentsAreIdempotentByEventAndBusinessFactAndAllowAnotherReservation() {
        Instant expiry = Instant.parse("2024-01-01T00:00:00Z");
        UUID id = UUID.randomUUID();
        var event =
                new ReservationExpiredEvent(
                        UUID.randomUUID(), id, volunteer, expiry, expiry.plusSeconds(1));
        recorder.recordIncident(event);
        recorder.recordIncident(event);
        recorder.recordIncident(
                new ReservationExpiredEvent(
                        UUID.randomUUID(), id, volunteer, expiry, expiry.plusSeconds(1)));
        recorder.recordIncident(
                new ReservationExpiredEvent(
                        UUID.randomUUID(), id, volunteer, expiry.plusSeconds(60), expiry.plusSeconds(61)));
        assertThat(
                jdbc.sql("select count(*) from delivery_reservation_incidents where lot_id=:id")
                        .param("id", id)
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void webFormsUseIndependentRolesAndCsrf() throws Exception {
        UUID id = lot(LotStatus.RESERVED, clock.instant()).getId();
        mvc.perform(get("/deliveries/{id}", id).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Підтвердити передачу")));
        mvc.perform(get("/deliveries/{id}", id).with(user(principal("VOLUNTEER", volunteer))))
                .andExpect(status().isOk())
                .andExpect(
                        content()
                                .string(
                                        org.hamcrest.Matchers.not(
                                                org.hamcrest.Matchers.containsString("id=\"actualWeightKg\""))));
        mvc.perform(
                        post("/deliveries/{id}/pickup", id)
                                .with(user(principal("DONOR", donor)))
                                .param("actualWeightKg", "10"))
                .andExpect(status().isForbidden());
    }

    @Test
    void reportPagesRenderRealData() throws Exception {
        saveReport("2023-01", new ReportScope(donor, ReportType.DONOR));
        UUID id =
                reports
                        .findByPeriodAndOrganizationIdAndReportType("2023-01", donor, ReportType.DONOR)
                        .getFirst()
                        .getId();
        mvc.perform(
                        get("/deliveries/reports")
                                .param("period", "2023-01")
                                .with(user(principal("DONOR", donor))))
                .andExpect(status().isOk());
        mvc.perform(get("/deliveries/reports/{id}", id).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk());
    }

    @Test
    void currentMonthPreviewIsLiveScopedAndDoesNotPersistSnapshots() throws Exception {
        Instant now = clock.instant();
        String period = java.time.YearMonth.from(now.atOffset(java.time.ZoneOffset.UTC)).toString();
        Instant start = java.time.YearMonth.parse(period).atDay(1)
                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        // If the test runs precisely at the month boundary, use the earliest instant in that month.
        Instant confirmedAt = now.minusSeconds(1).isBefore(start) ? start : now.minusSeconds(1);
        saveFinished(confirmedAt, LotStatus.CONFIRMED);
        long count = reports.count();
        mvc.perform(get("/deliveries/reports").param("period", period)
                        .with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(view().name("delivery/reports"))
                .andExpect(model().attribute("preview", true))
                .andExpect(result -> {
                    var rows = (List<?>) result.getModelAndView().getModel().get("reports");
                    assertThat(rows).hasSize(1);
                    var row = (MonthlyReportResponse) rows.getFirst();
                    assertThat(row.id()).isNull();
                    assertThat(row.organizationId()).isEqualTo(donor);
                    assertThat(row.data().confirmedCount()).isEqualTo(1);
                    assertThat(row.data().receivedWeightKg()).isEqualByComparingTo("10");
                });
        mvc.perform(get("/deliveries/reports/preview").param("period", period)
                        .param("type", "DONOR").param("organizationId", donor.toString())
                        .with(user(principal("DONOR", donor))))
                .andExpect(status().isOk());
        mvc.perform(get("/deliveries/reports/preview").param("period", period)
                        .param("type", "DONOR").param("organizationId", donor.toString())
                        .with(user(principal("DONOR", UUID.randomUUID()))))
                .andExpect(status().isNotFound());
        mvc.perform(get("/deliveries/reports").param("period", period)
                        .with(user("admin-test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("preview", true));
        assertThat(reports.count()).isEqualTo(count);
    }

    @Test
    void invalidReportPeriodRendersHtmlInsteadOfProblemJson() throws Exception {
        mvc.perform(get("/deliveries/reports").param("period", "invalid")
                        .with(user("admin-test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("delivery/reports"))
                .andExpect(model().attributeExists("errorMessage"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Autowired
    jakarta.persistence.EntityManager entityManager;
    @Autowired
    org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Test
    void cancellationCohortUsesTheStatusAtMonthEnd() throws Exception {
        Instant created = Instant.parse("2022-06-05T00:00:00Z");
        FoodLot lot = lot(LotStatus.CANCELLED, created);
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(
                        tx -> {
                            entityManager.persist(
                                    new LotStatusHistory(lot.getId(), null, LotStatus.DRAFT, created, "Створено"));
                            entityManager.persist(
                                    new LotStatusHistory(
                                            lot.getId(),
                                            LotStatus.DRAFT,
                                            LotStatus.PUBLISHED,
                                            created.plusSeconds(60),
                                            "Опубліковано"));
                            entityManager.persist(
                                    new LotStatusHistory(
                                            lot.getId(),
                                            LotStatus.PUBLISHED,
                                            LotStatus.CANCELLED,
                                            Instant.parse("2022-07-01T00:00:00Z"),
                                            "Пізніше скасовано"));
                        });
        saveReport("2022-06", new ReportScope(donor, ReportType.DONOR));
        UUID id =
                reports
                        .findByPeriodAndOrganizationIdAndReportType("2022-06", donor, ReportType.DONOR)
                        .getFirst()
                        .getId();
        mvc.perform(get("/api/v1/reports/{id}", id).with(user(principal("DONOR", donor))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cohortHistoryComplete").value(true))
                .andExpect(jsonPath("$.data.cancelledCount").value(0))
                .andExpect(jsonPath("$.data.cancellationPercent").value(0));
    }

    @Test
    void criticalIncidentsAreGroupedByUtcCalendarMonth() throws Exception {
        Instant when = Instant.parse("2021-01-31T23:59:59Z");
        for (int i = 0; i < 3; i++)
            recorder.recordIncident(
                    new ReservationExpiredEvent(
                            UUID.randomUUID(), UUID.randomUUID(), volunteer, when.minusSeconds(1), when));
        recorder.recordIncident(
                new ReservationExpiredEvent(
                        UUID.randomUUID(), UUID.randomUUID(), volunteer, when, when.plusSeconds(1)));
        saveReport("2021-01", new ReportScope(ReportScope.GLOBAL, ReportType.ADMIN));
        UUID id =
                reports
                        .findByPeriodAndOrganizationIdAndReportType(
                                "2021-01", ReportScope.GLOBAL, ReportType.ADMIN)
                        .getFirst()
                        .getId();
        mvc.perform(get("/api/v1/reports/{id}", id).with(user("admin-test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.criticalVolunteers[0].technicalNoShows").value(3));
    }

    @Test
    void onlyAdminCanGenerateReportsAndWebPostRequiresCsrf() throws Exception {
        mvc.perform(
                        post("/api/v1/reports/generate")
                                .with(user(principal("DONOR", donor)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"period\":\"2020-05\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/deliveries/reports/generate")
                                .with(user("admin-test").roles("ADMIN"))
                                .param("period", "2020-05"))
                .andExpect(status().isForbidden());
        mvc.perform(
                        post("/deliveries/reports/generate")
                                .with(user("admin-test").roles("ADMIN"))
                                .with(csrf())
                                .param("period", "2020-05"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/deliveries/reports?period=2020-05"));
    }

    @Autowired
    javax.sql.DataSource reportDataSource;
    @Autowired
    org.springframework.batch.core.repository.JobRepository batchRepository;

    private void saveReport(String period, ReportScope scope) {
        MonthlyReport report = aggregator.build(period, scope);
        if (report != null) reports.saveAndFlush(report);
    }

    private java.util.List<ReportScope> readAllScopes() throws Exception {
        var reader = new MonthlyReportBatchConfiguration().monthlyReportReader(reportDataSource);
        var context = new org.springframework.batch.infrastructure.item.ExecutionContext();
        java.util.List<ReportScope> scopes = new java.util.ArrayList<>();
        reader.open(context);
        try {
            ReportScope scope;
            while ((scope = reader.read()) != null) scopes.add(scope);
        } finally {
            reader.close();
        }
        return scopes;
    }

    private void addReportScopes(int count) {
        for (int i = 0; i < count; i++) {
            donor = UUID.randomUUID();
            lot(LotStatus.DRAFT, clock.instant());
        }
    }

    @Test
    void pagingReaderRestoresCheckpointAcrossPageBoundary() throws Exception {
        addReportScopes(20);
        var expected = readAllScopes();
        var checkpoint = new org.springframework.batch.infrastructure.item.ExecutionContext();
        var reader = new MonthlyReportBatchConfiguration().monthlyReportReader(reportDataSource);
        reader.open(checkpoint);
        try {
            for (int i = 0; i < 13; i++) assertThat(reader.read()).isEqualTo(expected.get(i));
            reader.update(checkpoint);
        } finally {
            reader.close();
        }
        assertThat(checkpoint.getInt("monthlyReportReader.read.count")).isEqualTo(13);
        var resumed = new MonthlyReportBatchConfiguration().monthlyReportReader(reportDataSource);
        resumed.open(checkpoint);
        java.util.List<ReportScope> remaining = new java.util.ArrayList<>();
        try {
            ReportScope scope;
            while ((scope = resumed.read()) != null) remaining.add(scope);
        } finally {
            resumed.close();
        }
        assertThat(remaining).containsExactlyElementsOf(expected.subList(13, expected.size()));
    }

    @Test
    void failedBatchRestartsAfterCommittedChunkWithoutReprocessingItsReports() throws Exception {
        addReportScopes(20);
        String period = "2020-06";
        var scopes = readAllScopes();
        ReportScope failing = scopes.get(MonthlyReportBatchConfiguration.CHUNK_SIZE);
        org.mockito.Mockito.doThrow(new IllegalStateException("Simulated processor failure"))
                .doCallRealMethod()
                .when(aggregator)
                .build(period, failing);
        assertThat(launcher.generate(period).status()).isEqualTo("FAILED");
        assertThat(reports.count()).isEqualTo(MonthlyReportBatchConfiguration.CHUNK_SIZE);
        var parameters =
                new org.springframework.batch.core.job.parameters.JobParametersBuilder()
                        .addString("period", period)
                        .toJobParameters();
        var failed = batchRepository.getLastJobExecution("monthlyReportJob", parameters);
        var failedStep =
                batchRepository.getStepExecution(failed.getStepExecutions().iterator().next().getId());
        assertThat(failedStep.getExecutionContext().getInt("monthlyReportReader.read.count"))
                .isEqualTo(MonthlyReportBatchConfiguration.CHUNK_SIZE);
        assertThat(launcher.generate(period).status()).isEqualTo("COMPLETED");
        assertThat(reports.count()).isEqualTo(scopes.size());
        for (ReportScope committed : scopes.subList(0, MonthlyReportBatchConfiguration.CHUNK_SIZE))
            org.mockito.Mockito.verify(aggregator, org.mockito.Mockito.times(1)).build(period, committed);
    }

    @Test
    void processorFiltersAnAlreadyPersistedReportWithoutOverwritingIt() {
        String period = "2020-07";
        saveReport(period, new ReportScope(donor, ReportType.DONOR));
        UUID original =
                reports
                        .findByPeriodAndOrganizationIdAndReportType(period, donor, ReportType.DONOR)
                        .getFirst()
                        .getId();
        // Make this donor scope visible to the paging reader.
        lot(LotStatus.DRAFT, clock.instant());
        assertThat(launcher.generate(period).status()).isEqualTo("COMPLETED");
        var parameters =
                new org.springframework.batch.core.job.parameters.JobParametersBuilder()
                        .addString("period", period)
                        .toJobParameters();
        var execution = batchRepository.getLastJobExecution("monthlyReportJob", parameters);
        assertThat(execution.getStepExecutions().iterator().next().getFilterCount()).isEqualTo(1);
        assertThat(
                reports
                        .findByPeriodAndOrganizationIdAndReportType(period, donor, ReportType.DONOR)
                        .getFirst()
                        .getId())
                .isEqualTo(original);
    }

    void saveFinished(Instant at, LotStatus status) {
        FoodLot lot = lot(status, at.minusSeconds(3600));
        Delivery delivery =
                new Delivery(
                        UUID.randomUUID(), lot, volunteer, at.minusSeconds(120), BigDecimal.TEN, false);
        delivery.setDestinationPoint(points.findById(point).orElseThrow());
        delivery.setDeliveredAt(at.minusSeconds(60));
        delivery.setConfirmedAt(at);
        delivery.setReceivedWeightKg(BigDecimal.TEN);
        deliveries.save(delivery);
    }
}

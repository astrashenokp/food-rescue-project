package com.example.foodrescue.lot;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.TestPrincipals;
import com.example.foodrescue.TestProfiles;
import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.internal.projection.DeliveryProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class QualityComplaintIntegrationTest {

    private static final String COMPLAINTS = "/api/v1/quality-complaints";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DeliveryProjection projection;

    private final UUID donor = UUID.randomUUID();

    @Test
    void submit_FundThatReceivedDelivery_ShouldCreateComplaintForDonorOfLot() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);

        ResultActions result = submit(lot, fundA()).andExpect(status().isCreated());

        UUID id = idFrom(result);
        assertThat(jdbc.sql("select cast(donor_org_id as varchar) from quality_complaints where id = ?")
                .param(id).query(String.class).single()).isEqualTo(donor.toString());
        assertThat(jdbc.sql("select status from quality_complaints where id = ?").param(id)
                .query(String.class).single()).isEqualTo("NEW");
    }

    @Test
    void submit_SecondComplaintForSameLotAndFund_ShouldReturnConflict() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);
        submit(lot, fundA()).andExpect(status().isCreated());

        submit(lot, fundA()).andExpect(status().isConflict());

        assertThat(jdbc.sql("select count(*) from quality_complaints where lot_id = ?").param(lot)
                .query(Long.class).single()).isEqualTo(1L);
    }

    @Test
    void submit_LotNeverDelivered_ShouldReturnUnprocessable() throws Exception {
        submit(UUID.randomUUID(), fundA()).andExpect(status().isUnprocessableContent());
    }

    @Test
    void submit_DeliveryReceivedByAnotherFund_ShouldReturnForbidden() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);

        submit(lot, TestPrincipals.coordinator(TestProfiles.FUND_B)).andExpect(status().isForbidden());

        assertThat(jdbc.sql("select count(*) from quality_complaints where lot_id = ?").param(lot)
                .query(Long.class).single()).isZero();
    }

    @Test
    void submit_UnverifiedFund_ShouldReturnForbidden() throws Exception {
        UUID fund = UUID.randomUUID();
        TestOrganizations.put(jdbc, fund, "FUND", false);
        UUID lot = receivedBy(fund);

        submit(lot, TestPrincipals.coordinator(fund)).andExpect(status().isForbidden());
    }

    @Test
    void submit_CoordinatorWithoutProfile_ShouldReturnForbidden() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);

        submit(lot, TestPrincipals.coordinator(null)).andExpect(status().isForbidden());
    }

    @Test
    void submit_ByDonorOrVolunteer_ShouldReturnForbidden() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);

        submit(lot, TestPrincipals.donor(donor)).andExpect(status().isForbidden());
        submit(lot, TestPrincipals.volunteer(TestProfiles.VOLUNTEER_A)).andExpect(status().isForbidden());
    }

    @Test
    void submit_InvalidBody_ShouldReturnBadRequest() throws Exception {
        mockMvc.perform(post(COMPLAINTS).with(fundA()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lotId\":null,\"description\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void findAll_ShouldBeScopedByRole() throws Exception {
        UUID lot = receivedBy(TestProfiles.FUND_A);
        UUID id = idFrom(submit(lot, fundA()).andExpect(status().isCreated()));
        String filter = "$[?(@.id == '%s')]".formatted(id);

        mockMvc.perform(get(COMPLAINTS).with(fundA())).andExpect(jsonPath(filter).isNotEmpty());
        mockMvc.perform(get(COMPLAINTS).with(TestPrincipals.coordinator(TestProfiles.FUND_B)))
                .andExpect(jsonPath(filter).isEmpty());
        mockMvc.perform(get(COMPLAINTS).with(TestPrincipals.donor(donor))).andExpect(jsonPath(filter).isNotEmpty());
        mockMvc.perform(get(COMPLAINTS).with(TestPrincipals.donor(UUID.randomUUID())))
                .andExpect(jsonPath(filter).isEmpty());
        mockMvc.perform(get(COMPLAINTS).with(TestPrincipals.admin())).andExpect(jsonPath(filter).isNotEmpty());
        mockMvc.perform(get(COMPLAINTS).with(TestPrincipals.volunteer(TestProfiles.VOLUNTEER_A)))
                .andExpect(status().isForbidden());
    }

    @Test
    void getById_ForeignFund_ShouldReturnForbidden() throws Exception {
        UUID id = idFrom(submit(receivedBy(TestProfiles.FUND_A), fundA()).andExpect(status().isCreated()));

        mockMvc.perform(get(COMPLAINTS + "/" + id).with(TestPrincipals.coordinator(TestProfiles.FUND_B)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(COMPLAINTS + "/" + id).with(fundA())).andExpect(status().isOk());
        mockMvc.perform(get(COMPLAINTS + "/" + UUID.randomUUID()).with(TestPrincipals.admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void review_Admin_ShouldConfirmOnceAndRejectSecondReview() throws Exception {
        UUID id = idFrom(submit(receivedBy(TestProfiles.FUND_A), fundA()).andExpect(status().isCreated()));

        review(id, true, TestPrincipals.admin()).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        review(id, false, TestPrincipals.admin()).andExpect(status().isConflict());

        assertThat(jdbc.sql("select status from quality_complaints where id = ?").param(id)
                .query(String.class).single()).isEqualTo("CONFIRMED");
    }

    @Test
    void review_NotAdmin_ShouldReturnForbidden() throws Exception {
        UUID id = idFrom(submit(receivedBy(TestProfiles.FUND_A), fundA()).andExpect(status().isCreated()));

        review(id, true, fundA()).andExpect(status().isForbidden());
        review(id, true, TestPrincipals.donor(donor)).andExpect(status().isForbidden());

        assertThat(jdbc.sql("select status from quality_complaints where id = ?").param(id)
                .query(String.class).single()).isEqualTo("NEW");
    }

    @Test
    void publish_AfterTwoConfirmedComplaints_ShouldGoToModeration() throws Exception {
        TestOrganizations.put(jdbc, donor, "DONOR", true);
        confirmComplaintAgainstDonor();
        confirmComplaintAgainstDonor();
        UUID lot = createLotAsDonor();

        mockMvc.perform(post("/api/v1/lots/" + lot + "/publication").with(TestPrincipals.donor(donor)))
                .andExpect(status().isOk());

        assertThat(jdbc.sql("select status from food_lots where id = ?").param(lot).query(String.class).single())
                .isEqualTo("PENDING_MODERATION");
    }

    @Test
    void publish_AfterOneConfirmedAndOneRejectedComplaint_ShouldPublishDirectly() throws Exception {
        TestOrganizations.put(jdbc, donor, "DONOR", true);
        confirmComplaintAgainstDonor();
        UUID rejectedId = idFrom(submit(receivedBy(TestProfiles.FUND_A), fundA()).andExpect(status().isCreated()));
        review(rejectedId, false, TestPrincipals.admin()).andExpect(status().isOk());
        UUID lot = createLotAsDonor();

        mockMvc.perform(post("/api/v1/lots/" + lot + "/publication").with(TestPrincipals.donor(donor)))
                .andExpect(status().isOk());

        assertThat(jdbc.sql("select status from food_lots where id = ?").param(lot).query(String.class).single())
                .isEqualTo("PUBLISHED");
    }

    @Test
    void lotVisibility_Coordinator_ShouldSeeOnlyLotsDeliveredToOwnFund() throws Exception {
        TestOrganizations.put(jdbc, donor, "DONOR", true);
        UUID lot = createLotAsDonor();
        projection.apply(metrics(lot, LotStatus.DELIVERED, TestProfiles.FUND_A));

        mockMvc.perform(get("/api/v1/lots/" + lot).with(fundA())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/lots/" + lot).with(TestPrincipals.coordinator(TestProfiles.FUND_B)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/lots").with(fundA()))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(lot)).isNotEmpty());
        mockMvc.perform(get("/api/v1/lots").with(TestPrincipals.coordinator(TestProfiles.FUND_B)))
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(lot)).isEmpty());
    }

    private void confirmComplaintAgainstDonor() throws Exception {
        UUID id = idFrom(submit(receivedBy(TestProfiles.FUND_A), fundA()).andExpect(status().isCreated()));
        review(id, true, TestPrincipals.admin()).andExpect(status().isOk());
    }

    private UUID createLotAsDonor() throws Exception {
        Instant now = Instant.now();
        String body = """
                {"donorOrgId":"%s","title":"Лот %s","category":"BAKERY",
                "items":[{"name":"Хліб","quantity":5,"unit":"KG"}],
                "totalWeightKg":5,"storageCondition":"ROOM","pickupAddress":"Київ, вул. Хлібна, 1",
                "pickupFrom":"%s","pickupTo":"%s"}
                """.formatted(donor, UUID.randomUUID(), now.plus(2, ChronoUnit.HOURS), now.plus(4, ChronoUnit.HOURS));
        return idFrom(mockMvc.perform(post("/api/v1/lots").with(TestPrincipals.donor(donor))
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                        .content(body))
                .andExpect(status().isCreated()));
    }

    private UUID receivedBy(UUID fund) {
        UUID lot = UUID.randomUUID();
        projection.apply(metrics(lot, LotStatus.CONFIRMED, fund));
        return lot;
    }

    private DeliveryMetricsEvent metrics(UUID lot, LotStatus status, UUID fund) {
        Instant at = Instant.now();
        return new DeliveryMetricsEvent(UUID.randomUUID(), lot, donor, UUID.randomUUID(), fund, status,
                BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, at, at, at, false);
    }

    private ResultActions submit(UUID lot, RequestPostProcessor principal) throws Exception {
        return mockMvc.perform(post(COMPLAINTS).with(principal).contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content("{\"lotId\":\"%s\",\"description\":\"Хліб був зіпсований\"}".formatted(lot)));
    }

    private ResultActions review(UUID id, boolean confirmed, RequestPostProcessor principal) throws Exception {
        return mockMvc.perform(post(COMPLAINTS + "/" + id + "/review").with(principal)
                .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                .content("{\"confirmed\":%s,\"comment\":\"Перевірено\"}".formatted(confirmed)));
    }

    private RequestPostProcessor fundA() {
        return TestPrincipals.coordinator(TestProfiles.FUND_A);
    }

    private UUID idFrom(ResultActions result) {
        String location = result.andReturn().getResponse().getHeader("Location");
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }
}

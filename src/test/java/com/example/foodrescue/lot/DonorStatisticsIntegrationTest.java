package com.example.foodrescue.lot;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.TestPrincipals;
import com.example.foodrescue.TestProfiles;
import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.StatusHistoryRecorder;
import com.example.foodrescue.lot.internal.projection.DeliveryProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class DonorStatisticsIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LotRepository lotRepository;

    @Autowired
    StatusHistoryRecorder historyRecorder;

    @Autowired
    DeliveryProjection projection;

    private final UUID donor = UUID.randomUUID();

    @Test
    void me_ShouldCountLotsCancellationsAndExpirationsWithoutBlamingDonorForReservationFailures() throws Exception {
        TestOrganizations.put(jdbc, donor, "DONOR", true);
        lotRepository.save(LotTestData.lot(donor, LotStatus.DRAFT, Instant.now(), 1));
        lotRepository.save(LotTestData.lot(donor, LotStatus.CANCELLED, Instant.now(), 1));
        UUID expiredAlone = lotRepository.save(LotTestData.lot(donor, LotStatus.EXPIRED, Instant.now(), 1)).getId();
        UUID expiredAfterReserve = lotRepository.save(LotTestData.lot(donor, LotStatus.EXPIRED, Instant.now(), 1))
                .getId();
        historyRecorder.recordTransition(expiredAlone, LotStatus.PUBLISHED, LotStatus.EXPIRED, "Вікно самовивозу минуло");
        historyRecorder.recordTransition(expiredAfterReserve, LotStatus.PUBLISHED, LotStatus.RESERVED, "Зарезервовано");
        historyRecorder.recordTransition(expiredAfterReserve, LotStatus.RESERVED, LotStatus.PUBLISHED, "Резерв знято");
        historyRecorder.recordTransition(expiredAfterReserve, LotStatus.PUBLISHED, LotStatus.EXPIRED, "Вікно самовивозу минуло");

        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.donor(donor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLots").value(4))
                .andExpect(jsonPath("$.cancelledLots").value(1))
                .andExpect(jsonPath("$.expiredLots").value(2))
                .andExpect(jsonPath("$.expiredAfterReservation").value(1))
                .andExpect(jsonPath("$.premoderationRequired").value(false));
    }

    @Test
    void me_ShouldAverageWeightDeviationAcrossHandovers() throws Exception {
        projection.apply(pickedUp("10", "9"));
        projection.apply(pickedUp("10", "7"));

        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.donor(donor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.measuredHandovers").value(2))
                .andExpect(jsonPath("$.averageWeightDeviationPercent").value(20.0));
    }

    @Test
    void me_DonorWithoutData_ShouldReturnZeros() throws Exception {
        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.donor(donor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLots").value(0))
                .andExpect(jsonPath("$.measuredHandovers").value(0))
                .andExpect(jsonPath("$.averageWeightDeviationPercent").value(0.0))
                .andExpect(jsonPath("$.confirmedDeliveries").value(0));
    }

    @Test
    void me_DonorWithoutProfile_ShouldReturnForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.donor(null)))
                .andExpect(status().isForbidden());
    }

    @Test
    void me_NotDonor_ShouldReturnForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.volunteer(TestProfiles.VOLUNTEER_A)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/donor-statistics/me").with(TestPrincipals.admin()))
                .andExpect(status().isForbidden());
    }

    @Test
    void byDonor_OnlyAdmin() throws Exception {
        mockMvc.perform(get("/api/v1/donor-statistics/" + donor).with(TestPrincipals.admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.donorOrgId").value(donor.toString()));
        mockMvc.perform(get("/api/v1/donor-statistics/" + donor).with(TestPrincipals.donor(donor)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/donor-statistics/" + donor).with(TestPrincipals.coordinator(TestProfiles.FUND_A)))
                .andExpect(status().isForbidden());
    }

    private DeliveryMetricsEvent pickedUp(String declared, String pickup) {
        Instant at = Instant.now();
        return new DeliveryMetricsEvent(UUID.randomUUID(), UUID.randomUUID(), donor, UUID.randomUUID(), null,
                LotStatus.PICKED_UP, new BigDecimal(declared), new BigDecimal(pickup), null, at, null, null, false);
    }
}

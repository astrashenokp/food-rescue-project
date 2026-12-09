package com.example.foodrescue.lot;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.internal.projection.DeliveryProjection;
import com.example.foodrescue.lot.internal.projection.ReceivedDeliveryRepository;
import com.example.foodrescue.lot.internal.projection.WeightAccuracy;
import com.example.foodrescue.lot.internal.projection.WeightAccuracyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class DeliveryProjectionIntegrationTest {

    private static final Instant AT = Instant.parse("2026-10-10T10:00:00Z");

    @Autowired
    DeliveryProjection projection;

    @Autowired
    ReceivedDeliveryRepository receivedDeliveries;

    @Autowired
    WeightAccuracyRepository weightAccuracies;

    private final UUID lotId = UUID.randomUUID();
    private final UUID donor = UUID.randomUUID();
    private final UUID fund = UUID.randomUUID();

    @Test
    void pickedUp_ShouldStoreDeviationOfDeclaredAndPickupWeight() {
        projection.apply(event(LotStatus.PICKED_UP, "10", "7.5", null, null));

        WeightAccuracy saved = weightAccuracies.findById(lotId).orElseThrow();
        assertThat(saved.getDonorOrgId()).isEqualTo(donor);
        assertThat(saved.getDeviationPercent()).isEqualByComparingTo("25.00");
    }

    @Test
    void pickedUp_PickupHeavierThanDeclared_ShouldUseAbsoluteDeviation() {
        projection.apply(event(LotStatus.PICKED_UP, "8", "10", null, null));

        assertThat(weightAccuracies.findById(lotId).orElseThrow().getDeviationPercent())
                .isEqualByComparingTo("25.00");
    }

    @Test
    void pickedUp_DuplicateEvent_ShouldKeepSingleRecordWithOriginalValues() {
        projection.apply(event(LotStatus.PICKED_UP, "10", "9", null, null));
        projection.apply(event(LotStatus.PICKED_UP, "10", "5", null, null));

        assertThat(weightAccuracies.countByDonorOrgId(donor)).isEqualTo(1L);
        assertThat(weightAccuracies.findById(lotId).orElseThrow().getDeviationPercent())
                .isEqualByComparingTo("10.00");
    }

    @Test
    void pickedUp_WithoutWeights_ShouldBeIgnored() {
        projection.apply(event(LotStatus.PICKED_UP, "10", null, null, null));
        projection.apply(event(LotStatus.PICKED_UP, null, "5", null, null));
        projection.apply(event(LotStatus.PICKED_UP, "0", "5", null, null));

        assertThat(weightAccuracies.existsById(lotId)).isFalse();
    }

    @Test
    void delivered_ShouldRememberReceivingFund() {
        projection.apply(event(LotStatus.DELIVERED, "10", "10", "10", fund));

        assertThat(receivedDeliveries.existsByLotIdAndRecipientOrgId(lotId, fund)).isTrue();
        assertThat(receivedDeliveries.findLotIdsByRecipientOrgId(fund)).containsExactly(lotId);
    }

    @Test
    void confirmed_AfterDeliveryWithoutRecipient_ShouldCompleteRecipientOnce() {
        projection.apply(event(LotStatus.DELIVERED, "10", "10", null, null));
        projection.apply(event(LotStatus.CONFIRMED, "10", "10", "10", fund));
        projection.apply(event(LotStatus.CONFIRMED, "10", "10", "10", UUID.randomUUID()));

        assertThat(receivedDeliveries.count()).isGreaterThanOrEqualTo(1L);
        assertThat(receivedDeliveries.findById(lotId).orElseThrow().getRecipientOrgId()).isEqualTo(fund);
    }

    @Test
    void disputedAndConfirmedDuplicates_ShouldNotCreateSecondRow() {
        projection.apply(event(LotStatus.DISPUTED, "10", "10", "6", fund));
        projection.apply(event(LotStatus.DISPUTED, "10", "10", "6", fund));

        assertThat(receivedDeliveries.findLotIdsByRecipientOrgId(fund)).hasSize(1);
    }

    @Test
    void failedAndOtherStatuses_ShouldNotTouchProjections() {
        projection.apply(event(LotStatus.FAILED, "10", "10", null, fund));

        assertThat(receivedDeliveries.existsById(lotId)).isFalse();
        assertThat(weightAccuracies.existsById(lotId)).isFalse();
    }

    private DeliveryMetricsEvent event(LotStatus status, String declared, String pickup, String received,
                                       UUID recipient) {
        return new DeliveryMetricsEvent(UUID.randomUUID(), lotId, donor, UUID.randomUUID(), recipient, status,
                decimal(declared), decimal(pickup), decimal(received), AT, AT, AT, false);
    }

    private BigDecimal decimal(String value) {
        return value == null ? null : new BigDecimal(value);
    }
}

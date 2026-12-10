package com.example.foodrescue.lot.internal.projection;

import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.internal.statistics.DonorStatisticsCache;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

@Component
public class DeliveryProjection {

    private static final Set<LotStatus> RECEIVED = Set.of(LotStatus.DELIVERED, LotStatus.CONFIRMED, LotStatus.DISPUTED);

    private final ReceivedDeliveryRepository receivedDeliveryRepository;
    private final WeightAccuracyRepository weightAccuracyRepository;

    public DeliveryProjection(ReceivedDeliveryRepository receivedDeliveryRepository,
                              WeightAccuracyRepository weightAccuracyRepository) {
        this.receivedDeliveryRepository = receivedDeliveryRepository;
        this.weightAccuracyRepository = weightAccuracyRepository;
    }

    @CacheEvict(cacheNames = DonorStatisticsCache.NAME, allEntries = true)
    @Transactional
    public void apply(DeliveryMetricsEvent event) {
        if (event.status() == LotStatus.PICKED_UP) {
            recordWeightAccuracy(event);
        } else if (RECEIVED.contains(event.status())) {
            recordReceived(event);
        }
    }

    private void recordWeightAccuracy(DeliveryMetricsEvent event) {
        BigDecimal declared = event.declaredWeightKg();
        BigDecimal pickup = event.pickupWeightKg();
        if (declared == null || pickup == null || declared.signum() <= 0 || event.donorOrgId() == null) {
            return;
        }
        if (weightAccuracyRepository.existsById(event.lotId())) {
            return;
        }
        Instant recordedAt = event.pickedUpAt() != null ? event.pickedUpAt() : Instant.now();
        weightAccuracyRepository.save(
                new WeightAccuracy(event.lotId(), event.donorOrgId(), declared, pickup, recordedAt));
    }

    private void recordReceived(DeliveryMetricsEvent event) {
        if (event.donorOrgId() == null) {
            return;
        }
        receivedDeliveryRepository.findById(event.lotId()).ifPresentOrElse(
                existing -> {
                    existing.completeRecipient(event.recipientOrgId());
                    receivedDeliveryRepository.save(existing);
                },
                () -> receivedDeliveryRepository.save(new ReceivedDelivery(event.lotId(), event.donorOrgId(),
                        event.recipientOrgId(), receivedAt(event))));
    }

    private Instant receivedAt(DeliveryMetricsEvent event) {
        if (event.confirmedAt() != null) {
            return event.confirmedAt();
        }
        return event.deliveredAt() != null ? event.deliveredAt() : Instant.now();
    }
}

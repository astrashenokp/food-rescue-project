package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.DemoData;
import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.delivery.DestinationPoint;
import com.example.foodrescue.delivery.DestinationPointRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Component
public class DeliveryDemoPoint implements CommandLineRunner {
    private static final UUID POINT = DemoData.DEMO_DESTINATION_POINT;
    private final DestinationPointRepository repository;
    private final LotRepository lotRepository;
    private final Clock clock;

    public DeliveryDemoPoint(DestinationPointRepository repository, LotRepository lotRepository, Clock clock) {
        this.repository = repository;
        this.lotRepository = lotRepository;
        this.clock = clock;
    }

    @Override
    public void run(String... args) {
        if (!repository.existsById(POINT)) {
            try {
                repository.saveAndFlush(
                        new DestinationPoint(
                                POINT,
                                DemoData.FUND,
                                "Демонстраційний пункт фонду",
                                "Київ, вул. Благодійна, 1",
                                "08:00-20:00",
                                Set.of(FoodCategory.values())));
            } catch (DataIntegrityViolationException ex) {
                if (!repository.existsById(POINT)) throw ex;
            }
        }
        assignExistingDemoReservation();
    }

    private void assignExistingDemoReservation() {
        // Only repair the still-active reservation seeded by an older version.
        Instant now = clock.instant();
        lotRepository.findByIdWithItems(DemoData.LOT_RESERVED)
                .filter(lot -> needsDestination(lot, now))
                .ifPresent(lot -> assignDemoDestination(lot, now));
    }

    private boolean needsDestination(FoodLot lot, Instant now) {
        return lot.getStatus() == LotStatus.RESERVED
                && DemoData.DEMO_VOLUNTEER.equals(lot.getReservedByVolunteerId())
                && DemoData.DONOR.equals(lot.getDonorOrgId())
                && lot.getDestinationPointId() == null
                && lot.getReservedUntil() != null && now.isBefore(lot.getReservedUntil())
                && lot.getPickupTo() != null && now.isBefore(lot.getPickupTo())
                && !lot.hasExpiredItemsAt(lot.getPickupTo());
    }

    private void assignDemoDestination(FoodLot lot, Instant now) {
        repository.findByIdWithCategories(POINT)
                .filter(point -> DemoData.FUND.equals(point.getOrganizationId())
                        && point.getAcceptedCategories().contains(lot.getCategory()))
                .ifPresent(point -> {
                    lot.assignDestination(point.getId(), now);
                    try {
                        lotRepository.saveAndFlush(lot);
                    } catch (OptimisticLockingFailureException _) {
                        // Another instance or a coordinator already modified the lot.
                    }
                });
    }
}

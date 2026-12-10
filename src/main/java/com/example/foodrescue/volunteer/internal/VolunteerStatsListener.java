package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.TransitTiming;
import com.example.foodrescue.delivery.DeliveryFinishedEvent;
import com.example.foodrescue.volunteer.VolunteerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
public class VolunteerStatsListener {
    private static final Logger log = LoggerFactory.getLogger(VolunteerStatsListener.class);
    private final VolunteerService volunteerService;
    private final VolunteerRepository volunteers;
    private final VolunteerDeliveryFactRepository facts;
    private final Duration transitTimeout;

    public VolunteerStatsListener(VolunteerService volunteerService, VolunteerRepository volunteers,
                                  VolunteerDeliveryFactRepository facts,
                                  @Value("${foodrescue.scheduling.transit-timeout}") Duration transitTimeout) {
        this.volunteerService = volunteerService;
        this.volunteers = volunteers;
        this.facts = facts;
        this.transitTimeout = transitTimeout;
    }

    @ApplicationModuleListener
    void on(DeliveryFinishedEvent event) {
        if (register(event.lotId(), event.volunteerId(), VolunteerDeliveryFact.Kind.FINISHED) != null) {
            volunteerService.recordOutcome(event.volunteerId(), event.outcome(), event.latePickup());
        }
    }

    @ApplicationModuleListener
    void on(DeliveryMetricsEvent event) {
        if (event.status() == LotStatus.FAILED) {
            VolunteerProfile volunteer = register(event.lotId(), event.volunteerId(), VolunteerDeliveryFact.Kind.FAILED);
            if (volunteer != null) {
                volunteer.recordFailedTransit();
                if (event.latePickup()) {
                    volunteer.recordLatePickup();
                }
            }
        } else if (event.status() == LotStatus.DELIVERED && event.pickedUpAt() != null
                && event.deliveredAt() != null && !event.deliveredAt().isBefore(event.pickedUpAt())) {
            VolunteerProfile volunteer = register(event.lotId(), event.volunteerId(), VolunteerDeliveryFact.Kind.DELIVERED);
            if (volunteer != null) {
                volunteer.recordDeliveredTransit(
                        TransitTiming.isLate(event.pickedUpAt(), event.deliveredAt(), transitTimeout));
            }
        }
    }

    private VolunteerProfile register(UUID lotId, UUID volunteerId, VolunteerDeliveryFact.Kind kind) {
        if (volunteerId == null) {
            return null;
        }
        VolunteerProfile volunteer = volunteers.findForUpdate(volunteerId).orElse(null);
        if (volunteer == null) {
            log.debug("Профіль волонтера {} для доставки {} відсутній", volunteerId, lotId);
            return null;
        }
        if (facts.existsByLotIdAndKind(lotId, kind)) {
            return null;
        }
        facts.save(new VolunteerDeliveryFact(lotId, kind));
        return volunteer;
    }
}

package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.ReservationExpiredEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationIncidentRecorder {
    private final ReservationIncidentRepository repository;

    public ReservationIncidentRecorder(ReservationIncidentRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void recordIncident(ReservationExpiredEvent event) {
        java.util.Objects.requireNonNull(event.eventId());
        java.util.Objects.requireNonNull(event.lotId());
        java.util.Objects.requireNonNull(event.volunteerId());
        java.util.Objects.requireNonNull(event.reservedUntil());
        java.util.Objects.requireNonNull(event.occurredAt());
        if (!exists(event)) repository.saveAndFlush(new ReservationIncident(event));
    }

    public boolean exists(ReservationExpiredEvent event) {
        return repository.existsById(event.eventId())
                || repository.existsByLotIdAndVolunteerIdAndReservedUntil(
                event.lotId(), event.volunteerId(), event.reservedUntil());
    }
}

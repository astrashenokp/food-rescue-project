package com.example.foodrescue.delivery.internal.report;

import com.example.foodrescue.common.ReservationExpiredEvent;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "delivery_reservation_incidents",
        uniqueConstraints =
        @UniqueConstraint(
                name = "uk_delivery_incident_fact",
                columnNames = {"lot_id", "volunteer_id", "reserved_until"}))
public class ReservationIncident {
    @Id
    private UUID eventId;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Column(name = "volunteer_id", nullable = false)
    private UUID volunteerId;

    @Column(name = "reserved_until", nullable = false)
    private Instant reservedUntil;

    @Column(nullable = false)
    private Instant occurredAt;

    protected ReservationIncident() {
    }

    public ReservationIncident(ReservationExpiredEvent event) {
        eventId = event.eventId();
        lotId = event.lotId();
        volunteerId = event.volunteerId();
        reservedUntil = event.reservedUntil();
        occurredAt = event.occurredAt();
    }

    public UUID getVolunteerId() {
        return volunteerId;
    }

}

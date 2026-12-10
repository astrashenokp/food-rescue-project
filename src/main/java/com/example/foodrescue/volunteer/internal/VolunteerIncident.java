package com.example.foodrescue.volunteer.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "volunteer_incidents", uniqueConstraints = @UniqueConstraint(
        columnNames = {"lot_id", "volunteer_id", "reserved_until", "type"}))
class VolunteerIncident {

    enum Type { TECHNICAL_NO_SHOW }

    @Id
    private UUID id;
    @Column(name = "lot_id", nullable = false)
    private UUID lotId;
    @Column(name = "volunteer_id", nullable = false)
    private UUID volunteerId;
    @Column(name = "reserved_until", nullable = false)
    private Instant reservedUntil;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;
    @Column(nullable = false)
    private Instant occurredAt;

    protected VolunteerIncident() {
    }

    VolunteerIncident(UUID id, UUID lotId, UUID volunteerId, Instant reservedUntil, Instant occurredAt) {
        this.id = id;
        this.lotId = lotId;
        this.volunteerId = volunteerId;
        this.reservedUntil = reservedUntil;
        this.type = Type.TECHNICAL_NO_SHOW;
        this.occurredAt = occurredAt;
    }
}

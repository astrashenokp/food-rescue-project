package com.example.foodrescue.volunteer.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.util.UUID;

@Entity
@Table(name = "volunteer_delivery_facts", uniqueConstraints = @UniqueConstraint(columnNames = {"lot_id", "kind"}))
class VolunteerDeliveryFact {

    enum Kind { FINISHED, DELIVERED, FAILED }

    @Id
    private UUID id;
    @Column(name = "lot_id", nullable = false)
    private UUID lotId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Kind kind;

    protected VolunteerDeliveryFact() {
    }

    VolunteerDeliveryFact(UUID lotId, Kind kind) {
        this.id = UUID.randomUUID();
        this.lotId = lotId;
        this.kind = kind;
    }
}

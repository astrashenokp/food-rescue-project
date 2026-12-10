package com.example.foodrescue.volunteer.internal;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "volunteer_delivery_facts", uniqueConstraints = @UniqueConstraint(columnNames = {"lot_id", "kind"}))
class VolunteerDeliveryFact {

    enum Kind {FINISHED, DELIVERED, FAILED}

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

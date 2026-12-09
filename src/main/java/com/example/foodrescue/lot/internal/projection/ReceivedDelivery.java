package com.example.foodrescue.lot.internal.projection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "received_deliveries")
public class ReceivedDelivery {

    @Id
    private UUID lotId;

    @Column(nullable = false)
    private UUID donorOrgId;

    private UUID recipientOrgId;

    @Column(nullable = false)
    private Instant receivedAt;

    protected ReceivedDelivery() {
    }

    public ReceivedDelivery(UUID lotId, UUID donorOrgId, UUID recipientOrgId, Instant receivedAt) {
        this.lotId = lotId;
        this.donorOrgId = donorOrgId;
        this.recipientOrgId = recipientOrgId;
        this.receivedAt = receivedAt;
    }

    public UUID getLotId() {
        return lotId;
    }

    public UUID getDonorOrgId() {
        return donorOrgId;
    }

    public UUID getRecipientOrgId() {
        return recipientOrgId;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public void completeRecipient(UUID recipientOrgId) {
        if (this.recipientOrgId == null) {
            this.recipientOrgId = recipientOrgId;
        }
    }
}

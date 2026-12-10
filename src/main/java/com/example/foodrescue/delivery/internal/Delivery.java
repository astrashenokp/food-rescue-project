package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.delivery.DestinationPoint;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "deliveries")
public class Delivery {

    private static final int MAX_CONFIRMATION_ATTEMPTS = 5;

    @Id
    private UUID id;

    @Version
    private Long version;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false, unique = true)
    private FoodLot lot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_point_id")
    private DestinationPoint destinationPoint;

    @Column(nullable = false)
    private UUID volunteerId;

    @Column(nullable = false)
    private Instant pickedUpAt;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal pickupWeightKg;

    @Column(nullable = false)
    private boolean latePickup;

    private Instant deliveredAt;

    @Column(length = 6)
    private String confirmationCode;

    @Column(nullable = false)
    private int failedConfirmationAttempts;

    private Instant confirmedAt;

    private Instant failedAt;

    @Column(precision = 10, scale = 2)
    private BigDecimal receivedWeightKg;

    protected Delivery() {
    }

    public Delivery(
            UUID id,
            FoodLot lot,
            UUID volunteerId,
            Instant pickedUpAt,
            BigDecimal pickupWeightKg,
            boolean latePickup) {
        this.id = id;
        this.lot = lot;
        this.volunteerId = volunteerId;
        this.pickedUpAt = pickedUpAt;
        this.pickupWeightKg = pickupWeightKg;
        this.latePickup = latePickup;
    }

    public UUID getId() {
        return id;
    }

    public FoodLot getLot() {
        return lot;
    }

    public DestinationPoint getDestinationPoint() {
        return destinationPoint;
    }

    public void setDestinationPoint(DestinationPoint destinationPoint) {
        this.destinationPoint = destinationPoint;
    }

    public UUID getVolunteerId() {
        return volunteerId;
    }

    public Instant getPickedUpAt() {
        return pickedUpAt;
    }

    public BigDecimal getPickupWeightKg() {
        return pickupWeightKg;
    }

    public boolean isLatePickup() {
        return latePickup;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }

    public String getConfirmationCode() {
        return confirmationCode;
    }

    public void setConfirmationCode(String confirmationCode) {
        this.confirmationCode = confirmationCode;
    }

    public boolean isConfirmationLocked() {
        return failedConfirmationAttempts >= MAX_CONFIRMATION_ATTEMPTS;
    }

    public int getFailedConfirmationAttempts() {
        return failedConfirmationAttempts;
    }

    public void registerFailedConfirmationAttempt() {
        failedConfirmationAttempts++;
    }

    public void resetConfirmationCode(String code) {
        confirmationCode = code;
        failedConfirmationAttempts = 0;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getFailedAt() {
        return failedAt;
    }

    public void setFailedAt(Instant failedAt) {
        this.failedAt = failedAt;
    }

    public void setConfirmedAt(Instant confirmedAt) {
        this.confirmedAt = confirmedAt;
    }

    public BigDecimal getReceivedWeightKg() {
        return receivedWeightKg;
    }

    public void setReceivedWeightKg(BigDecimal receivedWeightKg) {
        this.receivedWeightKg = receivedWeightKg;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Delivery other)) return false;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}

package com.example.foodrescue.lot.internal.projection;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "weight_accuracies")
public class WeightAccuracy {

    @Id
    private UUID lotId;

    @Column(nullable = false)
    private UUID donorOrgId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal declaredWeightKg;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal pickupWeightKg;

    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal deviationPercent;

    @Column(nullable = false)
    private Instant recordedAt;

    protected WeightAccuracy() {
    }

    public WeightAccuracy(UUID lotId, UUID donorOrgId, BigDecimal declaredWeightKg,
                          BigDecimal pickupWeightKg, Instant recordedAt) {
        this.lotId = lotId;
        this.donorOrgId = donorOrgId;
        this.declaredWeightKg = declaredWeightKg;
        this.pickupWeightKg = pickupWeightKg;
        this.deviationPercent = deviation(declaredWeightKg, pickupWeightKg);
        this.recordedAt = recordedAt;
    }

    public static BigDecimal deviation(BigDecimal declared, BigDecimal actual) {
        return declared.subtract(actual).abs()
                .multiply(BigDecimal.valueOf(100))
                .divide(declared, 2, RoundingMode.HALF_UP);
    }

    public UUID getLotId() {
        return lotId;
    }

    public UUID getDonorOrgId() {
        return donorOrgId;
    }

    public BigDecimal getDeclaredWeightKg() {
        return declaredWeightKg;
    }

    public BigDecimal getPickupWeightKg() {
        return pickupWeightKg;
    }

    public BigDecimal getDeviationPercent() {
        return deviationPercent;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}

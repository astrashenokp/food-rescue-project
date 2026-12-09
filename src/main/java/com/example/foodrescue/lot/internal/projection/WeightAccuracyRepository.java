package com.example.foodrescue.lot.internal.projection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface WeightAccuracyRepository extends JpaRepository<WeightAccuracy, UUID> {

    List<WeightAccuracy> findTop3ByDonorOrgIdOrderByRecordedAtDesc(UUID donorOrgId);

    long countByDonorOrgId(UUID donorOrgId);

    @Query("SELECT AVG(w.deviationPercent) FROM WeightAccuracy w WHERE w.donorOrgId = :donorOrgId")
    BigDecimal averageDeviation(@Param("donorOrgId") UUID donorOrgId);
}

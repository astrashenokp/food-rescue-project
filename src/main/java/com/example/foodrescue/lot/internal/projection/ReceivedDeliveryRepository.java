package com.example.foodrescue.lot.internal.projection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ReceivedDeliveryRepository extends JpaRepository<ReceivedDelivery, UUID> {

    boolean existsByLotIdAndRecipientOrgId(UUID lotId, UUID recipientOrgId);

    @Query("SELECT d.lotId FROM ReceivedDelivery d WHERE d.recipientOrgId = :recipientOrgId")
    List<UUID> findLotIdsByRecipientOrgId(@Param("recipientOrgId") UUID recipientOrgId);
}

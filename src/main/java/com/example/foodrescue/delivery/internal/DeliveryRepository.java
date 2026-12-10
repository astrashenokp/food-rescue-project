package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.LotStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    boolean existsByDestinationPointId(UUID destinationPointId);

    boolean existsByDestinationPointIdAndLotStatusIn(UUID destinationPointId, Collection<LotStatus> statuses);

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot l WHERE l.status = :status AND d.pickedUpAt <"
                    + " :before")
    List<Delivery> findStaleByLotStatus(
            @Param("status") LotStatus status, @Param("before") Instant before);

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot LEFT JOIN FETCH d.destinationPoint WHERE d.lot.id"
                    + " = :lotId")
    Optional<Delivery> findByLotIdWithLot(@Param("lotId") UUID lotId);

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot LEFT JOIN FETCH d.destinationPoint ORDER BY d.id")
    List<Delivery> findAllWithLotAndPoint();

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot LEFT JOIN FETCH d.destinationPoint "
                    + "WHERE d.volunteerId = :volunteerId ORDER BY d.id")
    List<Delivery> findAllByVolunteerIdWithLotAndPoint(@Param("volunteerId") UUID volunteerId);

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot l LEFT JOIN FETCH d.destinationPoint WHERE"
                    + " l.donorOrgId = :organizationId ORDER BY d.id")
    List<Delivery> findAllByDonor(@Param("organizationId") UUID organizationId);

    @Query(
            "SELECT d FROM Delivery d JOIN FETCH d.lot JOIN FETCH d.destinationPoint p WHERE"
                    + " p.organizationId = :organizationId ORDER BY d.id")
    List<Delivery> findAllByFund(@Param("organizationId") UUID organizationId);
}

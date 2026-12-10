package com.example.foodrescue.delivery.internal.report;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ReservationIncidentRepository extends JpaRepository<ReservationIncident, UUID> {
    boolean existsByLotIdAndVolunteerIdAndReservedUntil(
            UUID lotId, UUID volunteerId, Instant reservedUntil);

    @Query(
            "select i.volunteerId, count(i) from ReservationIncident i where i.occurredAt >= :start and"
                    + " i.occurredAt < :end group by i.volunteerId having count(i) >= 3")
    List<Object[]> criticalBetween(Instant start, Instant end);
}

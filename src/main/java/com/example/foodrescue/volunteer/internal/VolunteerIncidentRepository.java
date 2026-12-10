package com.example.foodrescue.volunteer.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

interface VolunteerIncidentRepository extends JpaRepository<VolunteerIncident, UUID> {

    boolean existsByLotIdAndVolunteerIdAndReservedUntilAndType(
            UUID lotId, UUID volunteerId, Instant reservedUntil, VolunteerIncident.Type type);

    long countByVolunteerIdAndTypeAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
            UUID volunteerId, VolunteerIncident.Type type, Instant from, Instant to);
}

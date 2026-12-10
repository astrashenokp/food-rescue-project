package com.example.foodrescue.volunteer.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

interface VolunteerDeliveryFactRepository extends JpaRepository<VolunteerDeliveryFact, UUID> {

    boolean existsByLotIdAndKind(UUID lotId, VolunteerDeliveryFact.Kind kind);
}

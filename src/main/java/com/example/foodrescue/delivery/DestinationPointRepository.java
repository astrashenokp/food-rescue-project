package com.example.foodrescue.delivery;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DestinationPointRepository extends JpaRepository<DestinationPoint, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM DestinationPoint p WHERE p.id = :id")
    Optional<DestinationPoint> findForUpdate(@Param("id") UUID id);

    boolean existsByName(String name);

    boolean existsByNameAndIdNot(String name, UUID id);

    @Query("SELECT DISTINCT p FROM DestinationPoint p LEFT JOIN FETCH p.acceptedCategories ORDER BY p.name")
    List<DestinationPoint> findAllWithCategories();

    @Query("SELECT DISTINCT p FROM DestinationPoint p LEFT JOIN FETCH p.acceptedCategories WHERE p.id = :id")
    Optional<DestinationPoint> findByIdWithCategories(@Param("id") UUID id);
}

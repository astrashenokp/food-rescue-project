package com.example.foodrescue.security.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    @Query("SELECT u.id FROM AppUser u WHERE u.profileId = :profileId AND u.role = :role AND u.enabled = true")
    List<UUID> findEnabledIds(@Param("profileId") UUID profileId, @Param("role") AppRole role);
}

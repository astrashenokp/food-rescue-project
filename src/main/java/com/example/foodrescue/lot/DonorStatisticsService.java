package com.example.foodrescue.lot;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.UUID;

public interface DonorStatisticsService {

    @PreAuthorize("hasRole('DONOR')")
    DonorStatistics getOwn();

    @PreAuthorize("hasRole('ADMIN')")
    DonorStatistics getFor(UUID donorOrgId);
}

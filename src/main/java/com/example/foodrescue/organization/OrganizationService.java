package com.example.foodrescue.organization;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.UUID;

public interface OrganizationService {

    @PreAuthorize("hasRole('ADMIN')")
    OrganizationResponse create(OrganizationRequest request);

    @PreAuthorize("hasRole('ADMIN')")
    OrganizationResponse update(UUID id, OrganizationRequest request);

    @PreAuthorize("hasRole('ADMIN')")
    OrganizationResponse setVerified(UUID id, boolean verified);

    @PreAuthorize("hasRole('ADMIN')")
    List<OrganizationResponse> findAll();

    @PreAuthorize("hasAnyRole('ADMIN', 'DONOR', 'COORDINATOR')")
    OrganizationResponse getById(UUID id);

    @PreAuthorize("hasAnyRole('DONOR', 'COORDINATOR')")
    OrganizationResponse getOwn();
}

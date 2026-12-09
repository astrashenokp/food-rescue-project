package com.example.foodrescue.organization.internal;

import com.example.foodrescue.organization.OrganizationType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    boolean existsByTaxId(String taxId);

    boolean existsByTaxIdAndIdNot(String taxId, UUID id);

    boolean existsByIdAndTypeAndVerifiedTrue(UUID id, OrganizationType type);
}

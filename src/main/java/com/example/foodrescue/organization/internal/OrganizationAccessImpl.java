package com.example.foodrescue.organization.internal;

import com.example.foodrescue.common.OrganizationAccess;
import com.example.foodrescue.organization.OrganizationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class OrganizationAccessImpl implements OrganizationAccess {

    private final OrganizationRepository organizationRepository;

    public OrganizationAccessImpl(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isVerifiedDonor(UUID organizationId) {
        return isVerified(organizationId, OrganizationType.DONOR);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isVerifiedFund(UUID organizationId) {
        return isVerified(organizationId, OrganizationType.FUND);
    }

    private boolean isVerified(UUID organizationId, OrganizationType type) {
        return organizationId != null && organizationRepository.existsByIdAndTypeAndVerifiedTrue(organizationId, type);
    }
}

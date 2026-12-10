package com.example.foodrescue.common;

import java.util.UUID;

public interface OrganizationAccess {
    boolean isVerifiedDonor(UUID organizationId);

    boolean isVerifiedFund(UUID organizationId);
}

package com.example.foodrescue.organization;

import com.example.foodrescue.organization.internal.OrganizationAccessImpl;
import com.example.foodrescue.organization.internal.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OrganizationAccessImplTest {

    private static final UUID ORGANIZATION = UUID.randomUUID();

    @Mock
    private OrganizationRepository organizationRepository;

    private OrganizationAccessImpl access;

    @BeforeEach
    void setUp() {
        access = new OrganizationAccessImpl(organizationRepository);
    }

    @Test
    void isVerifiedDonor_VerifiedDonor_ReturnsTrue() {
        given(organizationRepository.existsByIdAndTypeAndVerifiedTrue(ORGANIZATION, OrganizationType.DONOR))
                .willReturn(true);

        assertTrue(access.isVerifiedDonor(ORGANIZATION));
    }

    @Test
    void isVerifiedDonor_NotVerifiedOrWrongType_ReturnsFalse() {
        given(organizationRepository.existsByIdAndTypeAndVerifiedTrue(ORGANIZATION, OrganizationType.DONOR))
                .willReturn(false);

        assertFalse(access.isVerifiedDonor(ORGANIZATION));
    }

    @Test
    void isVerifiedFund_VerifiedFund_ReturnsTrue() {
        given(organizationRepository.existsByIdAndTypeAndVerifiedTrue(ORGANIZATION, OrganizationType.FUND))
                .willReturn(true);

        assertTrue(access.isVerifiedFund(ORGANIZATION));
    }

    @Test
    void isVerified_NullOrganization_ReturnsFalseWithoutQuery() {
        assertFalse(access.isVerifiedDonor(null));
        assertFalse(access.isVerifiedFund(null));

        verifyNoInteractions(organizationRepository);
    }
}

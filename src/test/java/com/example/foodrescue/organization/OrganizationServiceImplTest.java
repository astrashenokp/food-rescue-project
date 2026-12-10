package com.example.foodrescue.organization;

import com.example.foodrescue.common.BusinessRuleException;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.organization.internal.Address;
import com.example.foodrescue.organization.internal.Organization;
import com.example.foodrescue.organization.internal.OrganizationRepository;
import com.example.foodrescue.organization.internal.OrganizationServiceImpl;
import com.example.foodrescue.organization.internal.exception.DuplicateOrganizationException;
import com.example.foodrescue.organization.internal.exception.OrganizationNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceImplTest {

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private CurrentUser currentUser;

    private OrganizationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrganizationServiceImpl(organizationRepository, currentUser);
    }

    @Test
    void create_ValidRequest_SavesUnverifiedOrganizationWithAddress() {
        given(organizationRepository.existsByTaxId("12345678")).willReturn(false);
        given(organizationRepository.save(any(Organization.class))).willAnswer(invocation -> invocation.getArgument(0));

        OrganizationResponse response = service.create(request("12345678", 50.45, 30.52));

        ArgumentCaptor<Organization> captor = ArgumentCaptor.forClass(Organization.class);
        verify(organizationRepository).save(captor.capture());
        assertFalse(captor.getValue().isVerified());
        assertEquals("Київ", captor.getValue().getAddress().getCity());
        assertEquals(OrganizationType.DONOR, response.type());
        assertEquals(50.45, response.latitude());
        assertFalse(response.verified());
    }

    @Test
    void create_DuplicateTaxId_ThrowsConflictAndDoesNotSave() {
        given(organizationRepository.existsByTaxId("12345678")).willReturn(true);

        var testedRequest = request("12345678", null, null);
        assertThrows(DuplicateOrganizationException.class, () -> service.create(testedRequest));

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void create_OnlyOneCoordinate_ThrowsBusinessRuleAndDoesNotSave() {
        var testedRequest = request("12345678", 50.45, null);
        assertThrows(BusinessRuleException.class, () -> service.create(testedRequest));

        verify(organizationRepository, never()).save(any());
    }

    @Test
    void update_OtherOrganizationHasSameTaxId_ThrowsConflict() {
        UUID id = UUID.randomUUID();
        given(organizationRepository.findById(id)).willReturn(Optional.of(existing(id)));
        given(organizationRepository.existsByTaxIdAndIdNot("87654321", id)).willReturn(true);

        var testedRequest = request("87654321", null, null);
        assertThrows(DuplicateOrganizationException.class, () -> service.update(id, testedRequest));
    }

    @Test
    void update_UnknownOrganization_ThrowsNotFound() {
        UUID id = UUID.randomUUID();
        given(organizationRepository.findById(id)).willReturn(Optional.empty());

        var testedRequest = request("87654321", null, null);
        assertThrows(OrganizationNotFoundException.class, () -> service.update(id, testedRequest));
    }

    @Test
    void setVerified_ExistingOrganization_ChangesFlag() {
        UUID id = UUID.randomUUID();
        Organization organization = existing(id);
        given(organizationRepository.findById(id)).willReturn(Optional.of(organization));
        given(organizationRepository.save(organization)).willReturn(organization);

        OrganizationResponse response = service.setVerified(id, true);

        assertTrue(response.verified());
        assertTrue(organization.isVerified());
    }

    private OrganizationRequest request(String taxId, Double latitude, Double longitude) {
        return new OrganizationRequest("Пекарня", OrganizationType.DONOR, taxId, "+380441112233",
                "Київ", "вул. Хлібна", "2", latitude, longitude);
    }

    private Organization existing(UUID id) {
        return new Organization(id, "Пекарня", OrganizationType.DONOR, "12345678", "+380441112233",
                new Address("Київ", "вул. Хлібна", "2", null, null));
    }
    @Test
    void update_changedTaxIdRequiresNewVerification() {
        UUID id = UUID.randomUUID();
        Organization organization = existing(id);
        organization.setVerified(true);
        given(organizationRepository.findById(id)).willReturn(Optional.of(organization));
        given(organizationRepository.save(organization)).willReturn(organization);
        OrganizationResponse response = service.update(id, request("87654321", null, null));
        assertFalse(response.verified());
    }

}

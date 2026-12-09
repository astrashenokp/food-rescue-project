package com.example.foodrescue.organization.internal;

import com.example.foodrescue.common.AuditAction;
import com.example.foodrescue.common.CoordinatesCheck;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.organization.OrganizationRequest;
import com.example.foodrescue.organization.OrganizationResponse;
import com.example.foodrescue.organization.OrganizationService;
import com.example.foodrescue.organization.internal.exception.DuplicateOrganizationException;
import com.example.foodrescue.organization.internal.exception.OrganizationNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class OrganizationServiceImpl implements OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final CurrentUser currentUser;

    public OrganizationServiceImpl(OrganizationRepository organizationRepository, CurrentUser currentUser) {
        this.organizationRepository = organizationRepository;
        this.currentUser = currentUser;
    }

    @Override
    @AuditAction(action = "CREATE_ORGANIZATION")
    @Transactional
    public OrganizationResponse create(OrganizationRequest request) {
        CoordinatesCheck.requirePair(request.latitude(), request.longitude());
        if (organizationRepository.existsByTaxId(request.taxId())) {
            throw new DuplicateOrganizationException(request.taxId());
        }
        Organization organization = new Organization(UUID.randomUUID(), request.name(), request.type(),
                request.taxId(), request.contactPhone(), toAddress(request));
        return toResponse(organizationRepository.save(organization));
    }

    @Override
    @AuditAction(action = "UPDATE_ORGANIZATION")
    @Transactional
    public OrganizationResponse update(UUID id, OrganizationRequest request) {
        CoordinatesCheck.requirePair(request.latitude(), request.longitude());
        Organization organization = find(id);
        if (organizationRepository.existsByTaxIdAndIdNot(request.taxId(), id)) {
            throw new DuplicateOrganizationException(request.taxId());
        }
        organization.update(request.name(), request.type(), request.taxId(), request.contactPhone(), toAddress(request));
        return toResponse(organizationRepository.save(organization));
    }

    @Override
    @AuditAction(action = "VERIFY_ORGANIZATION")
    @Transactional
    public OrganizationResponse setVerified(UUID id, boolean verified) {
        Organization organization = find(id);
        organization.setVerified(verified);
        return toResponse(organizationRepository.save(organization));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationResponse> findAll() {
        return organizationRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationResponse getById(UUID id) {
        if (!isAdmin() && !id.equals(currentUser.profileId())) {
            throw new ForbiddenActionException("Доступ лише до власної організації");
        }
        return toResponse(find(id));
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationResponse getOwn() {
        UUID profileId = currentUser.profileId();
        if (profileId == null) {
            throw new ForbiddenActionException("До акаунта не прив'язано організацію");
        }
        return toResponse(find(profileId));
    }

    private Organization find(UUID id) {
        return organizationRepository.findById(id).orElseThrow(() -> new OrganizationNotFoundException(id));
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private Address toAddress(OrganizationRequest request) {
        return new Address(request.city(), request.street(), request.building(), request.latitude(), request.longitude());
    }

    private OrganizationResponse toResponse(Organization organization) {
        Address address = organization.getAddress();
        return new OrganizationResponse(organization.getId(), organization.getName(), organization.getType(),
                organization.getTaxId(), organization.isVerified(), organization.getContactPhone(),
                address.getCity(), address.getStreet(), address.getBuilding(),
                address.getLatitude(), address.getLongitude());
    }
}

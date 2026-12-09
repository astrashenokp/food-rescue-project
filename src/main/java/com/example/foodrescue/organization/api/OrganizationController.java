package com.example.foodrescue.organization.api;

import com.example.foodrescue.organization.OrganizationRequest;
import com.example.foodrescue.organization.OrganizationResponse;
import com.example.foodrescue.organization.OrganizationService;
import com.example.foodrescue.organization.VerificationRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @PostMapping
    public ResponseEntity<Void> create(@Valid @RequestBody OrganizationRequest request) {
        OrganizationResponse organization = organizationService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/organizations/" + organization.id())).build();
    }

    @GetMapping
    public List<OrganizationResponse> findAll() {
        return organizationService.findAll();
    }

    @GetMapping("/me")
    public OrganizationResponse getOwn() {
        return organizationService.getOwn();
    }

    @GetMapping("/{id}")
    public OrganizationResponse getById(@PathVariable UUID id) {
        return organizationService.getById(id);
    }

    @PutMapping("/{id}")
    public OrganizationResponse update(@PathVariable UUID id, @Valid @RequestBody OrganizationRequest request) {
        return organizationService.update(id, request);
    }

    @PostMapping("/{id}/verification")
    public OrganizationResponse verify(@PathVariable UUID id, @Valid @RequestBody VerificationRequest request) {
        return organizationService.setVerified(id, request.verified());
    }
}

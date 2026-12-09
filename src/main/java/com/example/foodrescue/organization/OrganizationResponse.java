package com.example.foodrescue.organization;

import java.util.UUID;

public record OrganizationResponse(
        UUID id, String name, OrganizationType type, String taxId, boolean verified,
        String contactPhone, String city, String street, String building,
        Double latitude, Double longitude) {
}

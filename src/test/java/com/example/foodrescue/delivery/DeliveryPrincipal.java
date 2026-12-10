package com.example.foodrescue.delivery;

import com.example.foodrescue.common.ProfileOwner;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public record DeliveryPrincipal(UUID profileId, String role, String username)
        implements UserDetails, ProfileOwner {
    @Override
    public UUID getProfileId() {
        return profileId;
    }

    @Override
    public UUID getUserId() {
        return UUID.nameUUIDFromBytes(
                (role + ":" + profileId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return "unused-test-password";
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    public static DeliveryPrincipal donor() {
        return new DeliveryPrincipal(com.example.foodrescue.common.DemoData.DONOR, "DONOR", "donor1");
    }

    public static DeliveryPrincipal coordinator() {
        return new DeliveryPrincipal(
                DeliveryOrganizationTestConfiguration.FUND, "COORDINATOR", "coordinator1");
    }
}

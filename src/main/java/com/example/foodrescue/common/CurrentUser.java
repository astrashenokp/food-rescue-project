package com.example.foodrescue.common;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class CurrentUser {

    public boolean hasRole(String role) {
        Authentication authentication = authentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    public UUID userId() {
        ProfileOwner owner = profileOwner();
        return owner == null ? null : owner.getUserId();
    }

    public UUID profileId() {
        ProfileOwner owner = profileOwner();
        return owner == null ? null : owner.getProfileId();
    }

    private Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private ProfileOwner profileOwner() {
        Authentication authentication = authentication();
        return authentication != null && authentication.getPrincipal() instanceof ProfileOwner owner
                ? owner : null;
    }
}

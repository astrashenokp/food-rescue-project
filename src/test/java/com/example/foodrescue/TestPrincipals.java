package com.example.foodrescue;

import com.example.foodrescue.security.user.AppRole;
import com.example.foodrescue.security.user.AppUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

public final class TestPrincipals {

    private TestPrincipals() {
    }

    public static RequestPostProcessor donor(UUID profileId) {
        return principal("donor", AppRole.DONOR, profileId);
    }

    public static RequestPostProcessor coordinator(UUID profileId) {
        return principal("coordinator", AppRole.COORDINATOR, profileId);
    }

    public static RequestPostProcessor volunteer(UUID profileId) {
        return principal("volunteer", AppRole.VOLUNTEER, profileId);
    }

    public static RequestPostProcessor admin() {
        return principal("admin", AppRole.ADMIN, null);
    }

    private static RequestPostProcessor principal(String username, AppRole role, UUID profileId) {
        AppUser user = new AppUser(UUID.randomUUID(), username, "password", role, profileId);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                user, user.getPassword(), user.getAuthorities()));
    }
}

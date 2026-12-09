package com.example.foodrescue;

import com.example.foodrescue.security.user.AppRole;
import com.example.foodrescue.security.user.AppUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithSecurityContextFactory;

import java.util.UUID;

public class WithProfileSecurityContextFactory implements WithSecurityContextFactory<WithProfile> {

    @Override
    public SecurityContext createSecurityContext(WithProfile annotation) {
        UUID profileId = annotation.profileId().isEmpty() ? null : UUID.fromString(annotation.profileId());
        AppUser principal = new AppUser(UUID.fromString(annotation.userId()), annotation.username(), "password",
                AppRole.valueOf(annotation.role()), profileId);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, principal.getPassword(), principal.getAuthorities()));
        return context;
    }
}

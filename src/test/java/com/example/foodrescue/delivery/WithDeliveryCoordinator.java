package com.example.foodrescue.delivery;

import org.springframework.security.test.context.support.WithSecurityContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@WithSecurityContext(factory = WithDeliveryCoordinator.Factory.class)
public @interface WithDeliveryCoordinator {
    class Factory
            implements org.springframework.security.test.context.support.WithSecurityContextFactory<
            WithDeliveryCoordinator> {
        public org.springframework.security.core.context.SecurityContext createSecurityContext(
                WithDeliveryCoordinator annotation) {
            var context =
                    org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
            var principal = DeliveryPrincipal.coordinator();
            context.setAuthentication(
                    org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                            .authenticated(principal, null, principal.getAuthorities()));
            return context;
        }
    }
}

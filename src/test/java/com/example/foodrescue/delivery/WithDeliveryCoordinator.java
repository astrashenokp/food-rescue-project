package com.example.foodrescue.delivery;

import java.lang.annotation.*;
import org.springframework.security.test.context.support.WithSecurityContext;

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

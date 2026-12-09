package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.delivery.DestinationPoint;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Ownership rules shared by the API, pages and reports. A missing profile never grants access. */
@Component
public class DeliveryAccess {
  private final CurrentUser currentUser;

  public DeliveryAccess(CurrentUser currentUser) {
    this.currentUser = currentUser;
  }

  public boolean hasRole(String role) {
    var authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.isAuthenticated()
        && authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
  }

  public UUID profileId() {
    return currentUser.profileId();
  }

  public boolean owns(UUID id) {
    return id != null && id.equals(profileId());
  }

  public boolean canRead(FoodLot lot, Delivery delivery) {
    return hasRole("ADMIN")
        || hasRole("DONOR") && owns(lot.getDonorOrgId())
        || hasRole("VOLUNTEER") && owns(lot.getReservedByVolunteerId())
        || hasRole("COORDINATOR")
            && delivery != null
            && delivery.getDestinationPoint() != null
            && owns(delivery.getDestinationPoint().getOrganizationId());
  }

  public void require(boolean allowed) {
    if (!allowed) {
      throw new ForbiddenActionException("Немає доступу до цієї операції або об'єкта");
    }
  }

  public void requireFundOwner(DestinationPoint point) {
    require(hasRole("COORDINATOR") && owns(point.getOrganizationId()));
  }
}

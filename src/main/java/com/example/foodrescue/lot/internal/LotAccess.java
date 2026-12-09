package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.LotStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class LotAccess {

    private final CurrentUser currentUser;

    public LotAccess(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    public boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ("ROLE_" + role).equals(authority.getAuthority()));
    }

    public UUID profileId() {
        return currentUser.profileId();
    }

    public boolean isOwner(FoodLot lot) {
        UUID profileId = currentUser.profileId();
        return profileId != null && profileId.equals(lot.getDonorOrgId());
    }

    public void requireOwner(FoodLot lot) {
        if (!isOwner(lot)) {
            throw new ForbiddenActionException("Лот належить іншій організації");
        }
    }

    public void requireOwnOrganization(UUID donorOrgId) {
        UUID profileId = currentUser.profileId();
        if (profileId == null || !profileId.equals(donorOrgId)) {
            throw new ForbiddenActionException("Лот можна створювати лише від власної організації");
        }
    }

    public boolean canView(FoodLot lot) {
        if (hasRole("ADMIN")) {
            return true;
        }
        if (hasRole("DONOR")) {
            return isOwner(lot);
        }
        if (hasRole("VOLUNTEER")) {
            UUID profileId = currentUser.profileId();
            return lot.getStatus() == LotStatus.PUBLISHED
                    || (profileId != null && profileId.equals(lot.getReservedByVolunteerId()));
        }
        return false;
    }

    public void requireView(FoodLot lot) {
        if (!canView(lot)) {
            throw new ForbiddenActionException("Немає доступу до цього лота");
        }
    }
}

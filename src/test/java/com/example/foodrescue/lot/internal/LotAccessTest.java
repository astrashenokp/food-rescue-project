package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.security.user.AppRole;
import com.example.foodrescue.security.user.AppUser;
import com.example.foodrescue.lot.internal.projection.ReceivedDeliveryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LotAccessTest {

    private final ReceivedDeliveryRepository receivedDeliveries = Mockito.mock(ReceivedDeliveryRepository.class);
    private final LotAccess access = new LotAccess(new CurrentUser(), receivedDeliveries);
    private final UUID ownProfile = UUID.randomUUID();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void isOwner_SameProfile_ShouldBeTrue() {
        login(AppRole.DONOR, ownProfile);

        assertThat(access.isOwner(lot(ownProfile, LotStatus.DRAFT))).isTrue();
    }

    @Test
    void isOwner_OtherProfile_ShouldBeFalse() {
        login(AppRole.DONOR, ownProfile);

        assertThat(access.isOwner(lot(UUID.randomUUID(), LotStatus.DRAFT))).isFalse();
    }

    @Test
    void isOwner_NullProfile_ShouldNeverGrantAccess() {
        login(AppRole.DONOR, null);

        assertThat(access.isOwner(lot(null, LotStatus.DRAFT))).isFalse();
    }

    @Test
    void requireOwner_ForeignLot_ShouldThrowForbidden() {
        login(AppRole.DONOR, ownProfile);

        var testedLot = lot(UUID.randomUUID(), LotStatus.DRAFT);
        assertThatThrownBy(() -> access.requireOwner(testedLot))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void requireOwnOrganization_OtherOrganization_ShouldThrowForbidden() {
        login(AppRole.DONOR, ownProfile);

        var unknownId = UUID.randomUUID();
        assertThatThrownBy(() -> access.requireOwnOrganization(unknownId))
                .isInstanceOf(ForbiddenActionException.class);
        assertThatCode(() -> access.requireOwnOrganization(ownProfile)).doesNotThrowAnyException();
    }

    @Test
    void canView_Admin_ShouldSeeAnyLot() {
        login(AppRole.ADMIN, null);

        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.DRAFT))).isTrue();
    }

    @Test
    void canView_Donor_ShouldSeeOnlyOwnLots() {
        login(AppRole.DONOR, ownProfile);

        assertThat(access.canView(lot(ownProfile, LotStatus.DRAFT))).isTrue();
        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.PUBLISHED))).isFalse();
    }

    @Test
    void canView_Volunteer_ShouldSeePublishedAndOwnReservedLots() {
        login(AppRole.VOLUNTEER, ownProfile);
        FoodLot reservedByMe = lot(UUID.randomUUID(), LotStatus.RESERVED);
        reservedByMe.setReservedByVolunteerId(ownProfile);

        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.PUBLISHED))).isTrue();
        assertThat(access.canView(reservedByMe)).isTrue();
        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.RESERVED))).isFalse();
        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.DRAFT))).isFalse();
    }

    @Test
    void canView_Coordinator_ShouldNotSeeLotsWithoutReceivedDelivery() {
        login(AppRole.COORDINATOR, ownProfile);

        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.PUBLISHED))).isFalse();
    }

    @Test
    void canView_Coordinator_ShouldSeeLotReceivedByOwnFund() {
        login(AppRole.COORDINATOR, ownProfile);
        FoodLot lot = lot(UUID.randomUUID(), LotStatus.DELIVERED);
        Mockito.when(receivedDeliveries.existsByLotIdAndRecipientOrgId(lot.getId(), ownProfile)).thenReturn(true);

        assertThat(access.canView(lot)).isTrue();
    }

    @Test
    void canView_CoordinatorWithoutProfile_ShouldNeverSeeLots() {
        login(AppRole.COORDINATOR, null);

        assertThat(access.canView(lot(UUID.randomUUID(), LotStatus.DELIVERED))).isFalse();
        assertThat(access.receivedLotIds()).isEmpty();
    }

    @Test
    void requireView_Denied_ShouldThrowForbidden() {
        login(AppRole.DONOR, ownProfile);

        var testedLot = lot(UUID.randomUUID(), LotStatus.DRAFT);
        assertThatThrownBy(() -> access.requireView(testedLot))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void hasRole_WithoutAuthentication_ShouldBeFalse() {
        assertThat(access.hasRole("DONOR")).isFalse();
    }

    private void login(AppRole role, UUID profileId) {
        AppUser user = new AppUser(UUID.randomUUID(), "user", "password", role, profileId);
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                user, user.getPassword(), user.getAuthorities()));
    }

    private FoodLot lot(UUID donorOrgId, LotStatus status) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(donorOrgId);
        lot.setStatus(status);
        return lot;
    }
}

package com.example.foodrescue.delivery;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.internal.Delivery;
import com.example.foodrescue.delivery.internal.DeliveryRepository;
import com.example.foodrescue.delivery.internal.DeliveryServiceImpl;
import com.example.foodrescue.delivery.internal.exception.ConfirmationAttemptsExceededException;
import com.example.foodrescue.delivery.internal.exception.DestinationPointInUseException;
import com.example.foodrescue.delivery.internal.exception.DuplicateDestinationPointException;
import com.example.foodrescue.delivery.internal.exception.InvalidConfirmationCodeException;
import com.example.foodrescue.delivery.internal.strategy.BakeryTolerance;
import com.example.foodrescue.delivery.internal.strategy.GroceryTolerance;
import com.example.foodrescue.delivery.internal.strategy.PreparedMealTolerance;
import com.example.foodrescue.delivery.internal.strategy.VegetablesTolerance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-09-20T12:00:00Z");
    private static final UUID LOT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID DONOR_ID = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
    private static final UUID VOLUNTEER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID POINT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    @Mock
    private LotRepository lotRepository;
    @Mock
    private LotStatusChanger statusChanger;
    @Mock
    private StatusHistoryRecorder historyRecorder;
    @Mock
    private DestinationPointRepository destinationPointRepository;
    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Spy
    private CurrentUser currentUser = new CurrentUser();

    @Mock
    private org.springframework.beans.factory.ObjectProvider<
            com.example.foodrescue.common.OrganizationAccess>
            organizations;

    @Mock
    private com.example.foodrescue.common.OrganizationAccess organizationAccess;
    private static final UUID FUND_ID = UUID.fromString("00000000-0000-0000-0000-00000000f001");

    private DeliveryServiceImpl service;

    @BeforeEach
    void setUp() {
        service =
                new DeliveryServiceImpl(
                        lotRepository,
                        statusChanger,
                        historyRecorder,
                        destinationPointRepository,
                        deliveryRepository,
                        List.of(
                                new PreparedMealTolerance(),
                                new BakeryTolerance(),
                                new VegetablesTolerance(),
                                new GroceryTolerance()),
                        eventPublisher,
                        Clock.fixed(NOW, ZoneOffset.UTC),
                        new com.example.foodrescue.delivery.internal.DeliveryAccess(currentUser),
                        Duration.ofHours(6),
                        organizations);
        org.mockito.Mockito.lenient()
                .when(organizations.getIfAvailable())
                .thenReturn(organizationAccess);
        org.mockito.Mockito.lenient().when(organizationAccess.isVerifiedFund(FUND_ID)).thenReturn(true);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    private void asCoordinator() {
        given(currentUser.profileId()).willReturn(FUND_ID);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                "coordinator1", null, List.of(new SimpleGrantedAuthority("ROLE_COORDINATOR"))));
    }

    private void asVolunteer(UUID profileId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                "volunteer1", null, List.of(new SimpleGrantedAuthority("ROLE_VOLUNTEER"))));
        org.mockito.Mockito.lenient().when(currentUser.profileId()).thenReturn(profileId);
    }

    private void asDonor(UUID profileId) {
        given(currentUser.profileId()).willReturn(profileId);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                "donor1", null, List.of(new SimpleGrantedAuthority("ROLE_DONOR"))));
    }

    private FoodLot lot(LotStatus status, FoodCategory category) {
        FoodLot lot = new FoodLot(LOT_ID);
        lot.setDonorOrgId(DONOR_ID);
        lot.setReservedByVolunteerId(VOLUNTEER_ID);
        lot.setCategory(category);
        lot.assignDestination(POINT_ID, NOW);
        lot.setTotalWeightKg(new BigDecimal("10"));
        lot.setPickupFrom(NOW.minusSeconds(60));
        lot.setPickupTo(NOW.plusSeconds(3600));
        lot.setReservedUntil(NOW.plusSeconds(1800));
        lot.setStatus(status);
        return lot;
    }

    private DestinationPoint point(Set<FoodCategory> categories) {
        return new DestinationPoint(
                POINT_ID, FUND_ID, "Благодійний центр", "вул. Центральна, 10", "09:00-18:00", categories);
    }

    private Delivery delivery(FoodLot lot) {
        Delivery delivery =
                new Delivery(UUID.randomUUID(), lot, VOLUNTEER_ID, NOW, new BigDecimal("10.00"), false);
        delivery.setDestinationPoint(point(Set.of(FoodCategory.BAKERY)));
        delivery.setDeliveredAt(NOW);
        delivery.setConfirmationCode("123456");
        return delivery;
    }

    @Test
    void createDestinationPoint_uniqueName_savesAndReturnsDto() {
        asCoordinator();
        DestinationPointRequest request =
                new DestinationPointRequest(
                        FUND_ID,
                        "Благодійний центр",
                        "вул. Центральна, 10",
                        "09:00-18:00",
                        Set.of(FoodCategory.BAKERY));
        given(destinationPointRepository.existsByName(request.name())).willReturn(false);
        given(destinationPointRepository.save(any(DestinationPoint.class)))
                .willAnswer(invocation -> invocation.getArgument(0));

        DestinationPointResponse result = service.createDestinationPoint(request);

        assertEquals(request.name(), result.name());
        assertEquals(request.acceptedCategories(), result.acceptedCategories());
        verify(destinationPointRepository).existsByName(request.name());
        verify(destinationPointRepository).save(any(DestinationPoint.class));
    }

    @Test
    void updateDestinationPoint_duplicateName_throwsAndDoesNotSave() {
        asCoordinator();
        DestinationPoint existing = point(Set.of(FoodCategory.BAKERY));
        DestinationPointRequest request =
                new DestinationPointRequest(
                        FUND_ID, "Інший центр", "вул. Нова, 1", "10:00-19:00", Set.of(FoodCategory.GROCERY));
        given(destinationPointRepository.findForUpdate(POINT_ID))
                .willReturn(Optional.of(existing));
        given(destinationPointRepository.existsByNameAndIdNot(request.name(), POINT_ID))
                .willReturn(true);

        assertThrows(
                DuplicateDestinationPointException.class,
                () -> service.updateDestinationPoint(POINT_ID, request));

        verify(destinationPointRepository, never()).save(any());
    }

    @Test
    void deleteDestinationPoint_usedByDelivery_throwsAndDoesNotDelete() {
        asCoordinator();
        DestinationPoint existing = point(Set.of(FoodCategory.BAKERY));
        given(destinationPointRepository.findForUpdate(POINT_ID)).willReturn(Optional.of(existing));
        given(deliveryRepository.existsByDestinationPointId(POINT_ID)).willReturn(true);

        assertThrows(
                DestinationPointInUseException.class, () -> service.deleteDestinationPoint(POINT_ID));

        verify(destinationPointRepository, never()).delete(any());
        verify(deliveryRepository, never()).existsByDestinationPointIdAndLotStatusIn(any(), any());
    }

    @Test
    void deleteDestinationPoint_usedByActiveLot_throwsAndDoesNotDelete() {
        asCoordinator();
        given(destinationPointRepository.findForUpdate(POINT_ID))
                .willReturn(Optional.of(point(Set.of(FoodCategory.BAKERY))));
        given(lotRepository.existsByDestinationPointIdAndStatusIn(POINT_ID,
                Set.of(LotStatus.PUBLISHED, LotStatus.RESERVED, LotStatus.PICKED_UP, LotStatus.DELIVERED)))
                .willReturn(true);

        assertThrows(DestinationPointInUseException.class, () -> service.deleteDestinationPoint(POINT_ID));

        verify(destinationPointRepository, never()).delete(any());
        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void pickup_reservedLot_createsJpaDelivery() {
        asDonor(DONOR_ID);
        FoodLot lot = lot(LotStatus.RESERVED, FoodCategory.BAKERY);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(destinationPointRepository.findByIdWithCategories(POINT_ID))
                .willReturn(Optional.of(point(Set.of(FoodCategory.BAKERY))));
        doAnswer(
                invocation -> {
                    lot.setStatus(LotStatus.PICKED_UP);
                    return null;
                })
                .when(statusChanger)
                .transition(lot, LotStatus.PICKED_UP, "Лот передано волонтеру");
        ArgumentCaptor<Delivery> captor = ArgumentCaptor.forClass(Delivery.class);

        DeliveryResponse response = service.pickup(LOT_ID, new PickupRequest(new BigDecimal("12.50")));

        verify(deliveryRepository).save(captor.capture());
        assertEquals(lot, captor.getValue().getLot());
        assertEquals(VOLUNTEER_ID, captor.getValue().getVolunteerId());
        assertEquals(POINT_ID, captor.getValue().getDestinationPoint().getId());
        assertEquals(LotStatus.PICKED_UP, response.lotStatus());
        verify(lotRepository).save(lot);
    }

    @Test
    void deliver_acceptedCategory_updatesExistingDelivery() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = lot(LotStatus.PICKED_UP, FoodCategory.BAKERY);
        Delivery delivery = delivery(lot);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        doAnswer(
                invocation -> {
                    lot.setStatus(LotStatus.DELIVERED);
                    return null;
                })
                .when(statusChanger)
                .transition(lot, LotStatus.DELIVERED, "Доставлено до пункту призначення");

        DeliveryResponse response = service.deliver(LOT_ID, new DeliveryRequest(POINT_ID));

        assertEquals(POINT_ID, response.destinationPointId());
        assertEquals(LotStatus.DELIVERED, response.lotStatus());
        verify(deliveryRepository).save(delivery);
        verify(lotRepository).save(lot);
    }

    @Test
    void confirm_validCode_publishesEventLast() {
        asCoordinator();
        FoodLot lot = lot(LotStatus.DELIVERED, FoodCategory.BAKERY);
        Delivery delivery = delivery(lot);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        doAnswer(
                invocation -> {
                    lot.setStatus(LotStatus.CONFIRMED);
                    return null;
                })
                .when(statusChanger)
                .transition(lot, LotStatus.CONFIRMED, "Отримання підтверджено");

        DeliveryResponse response =
                service.confirm(LOT_ID, new ConfirmationRequest("123456", new BigDecimal("10.00")));

        assertEquals(LotStatus.CONFIRMED, response.lotStatus());
        assertEquals(new BigDecimal("10.00"), response.receivedWeightKg());
        verify(deliveryRepository).save(delivery);
        verify(lotRepository).save(lot);
        verify(eventPublisher).publishEvent(any(DeliveryFinishedEvent.class));
    }

    @Test
    void getDeliveries_usesJoinFetchRepositoryMethod() {
        asCoordinator();
        FoodLot lot = lot(LotStatus.DELIVERED, FoodCategory.BAKERY);
        given(deliveryRepository.findAllByFund(FUND_ID)).willReturn(List.of(delivery(lot)));

        List<DeliveryResponse> result = service.getDeliveries();

        assertEquals(1, result.size());
        verify(deliveryRepository).findAllByFund(FUND_ID);
        verifyNoMoreInteractions(deliveryRepository);
    }

    @Test
    void pickup_anotherVolunteer_isForbiddenBeforeStatusChange() {
        UUID stranger = UUID.randomUUID();
        asVolunteer(stranger);
        FoodLot lot = lot(LotStatus.RESERVED, FoodCategory.BAKERY);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        var testedRequest = new PickupRequest(new BigDecimal("10.00"));
        assertThrows(
                ForbiddenActionException.class,
                () -> service.pickup(LOT_ID, testedRequest));

        verifyNoMoreInteractions(deliveryRepository, statusChanger);
        assertEquals(LotStatus.RESERVED, lot.getStatus());
    }

    @Test
    void deliver_anotherVolunteer_isForbiddenBeforeDestinationLookup() {
        asVolunteer(UUID.randomUUID());
        FoodLot lot = lot(LotStatus.PICKED_UP, FoodCategory.BAKERY);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery(lot)));

        var testedRequest = new DeliveryRequest(POINT_ID);
        assertThrows(
                ForbiddenActionException.class,
                () -> service.deliver(LOT_ID, testedRequest));

        verifyNoMoreInteractions(destinationPointRepository, statusChanger);
    }

    @Test
    void confirm_anotherVolunteer_isForbiddenEvenWithCorrectCode() {
        asVolunteer(UUID.randomUUID());
        FoodLot lot = lot(LotStatus.DELIVERED, FoodCategory.BAKERY);
        Delivery delivery = delivery(lot);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));

        var testedRequest = new ConfirmationRequest("123456", new BigDecimal("10.00"));
        assertThrows(
                ForbiddenActionException.class,
                () -> service.confirm(LOT_ID, testedRequest));

        assertEquals(0, delivery.getFailedConfirmationAttempts());
        verify(deliveryRepository, never()).save(any());
        verifyNoMoreInteractions(eventPublisher, statusChanger);
    }

    @Test
    void getDeliveries_volunteerSeesOnlyOwnDeliveries() {
        asVolunteer(VOLUNTEER_ID);
        given(deliveryRepository.findAllByVolunteerIdWithLotAndPoint(VOLUNTEER_ID))
                .willReturn(List.of(delivery(lot(LotStatus.DELIVERED, FoodCategory.BAKERY))));

        List<DeliveryResponse> result = service.getDeliveries();

        assertEquals(1, result.size());
        assertEquals(VOLUNTEER_ID, result.getFirst().volunteerId());
        verify(deliveryRepository, never()).findAllWithLotAndPoint();
    }

    @Test
    void getDelivery_anotherVolunteer_isForbidden() {
        asVolunteer(UUID.randomUUID());
        given(deliveryRepository.findByLotIdWithLot(LOT_ID))
                .willReturn(Optional.of(delivery(lot(LotStatus.DELIVERED, FoodCategory.BAKERY))));

        assertThrows(ForbiddenActionException.class, () -> service.getDelivery(LOT_ID));
    }

    @Test
    void getDelivery_coordinatorCanSeeOwnFundDelivery() {
        asCoordinator();
        given(deliveryRepository.findByLotIdWithLot(LOT_ID))
                .willReturn(Optional.of(delivery(lot(LotStatus.DELIVERED, FoodCategory.BAKERY))));

        assertEquals(VOLUNTEER_ID, service.getDelivery(LOT_ID).volunteerId());
    }

    @Test
    void confirm_fiveWrongCodes_lockTheDeliveryAndPersistEachAttempt() {
        asCoordinator();
        Delivery delivery = delivery(lot(LotStatus.DELIVERED, FoodCategory.BAKERY));
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        ConfirmationRequest invalid = new ConfirmationRequest("000000", new BigDecimal("10.00"));
        ConfirmationRequest correct = new ConfirmationRequest("123456", new BigDecimal("10.00"));

        for (int i = 0; i < 4; i++) {
            assertThrows(InvalidConfirmationCodeException.class, () -> service.confirm(LOT_ID, invalid));
        }
        assertThrows(
                ConfirmationAttemptsExceededException.class, () -> service.confirm(LOT_ID, invalid));
        assertEquals(5, delivery.getFailedConfirmationAttempts());
        assertThrows(
                ConfirmationAttemptsExceededException.class, () -> service.confirm(LOT_ID, correct));

        verify(deliveryRepository, times(5)).save(delivery);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void deliver_generatesSixDigitConfirmationCode() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = lot(LotStatus.PICKED_UP, FoodCategory.BAKERY);
        Delivery delivery = delivery(lot);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        doAnswer(
                invocation -> {
                    lot.setStatus(LotStatus.DELIVERED);
                    return null;
                })
                .when(statusChanger)
                .transition(lot, LotStatus.DELIVERED, "Доставлено до пункту призначення");

        service.deliver(LOT_ID, new DeliveryRequest(POINT_ID));

        org.junit.jupiter.api.Assertions.assertTrue(delivery.getConfirmationCode().matches("\\d{6}"));
    }

    @Test
    void pickup_otherDonorCannotConfirmHandover() {
        asDonor(UUID.randomUUID());
        given(lotRepository.findById(LOT_ID))
                .willReturn(Optional.of(lot(LotStatus.RESERVED, FoodCategory.BAKERY)));
        var testedRequest = new PickupRequest(BigDecimal.TEN);
        assertThrows(
                ForbiddenActionException.class,
                () -> service.pickup(LOT_ID, testedRequest));
        verifyNoMoreInteractions(deliveryRepository, statusChanger);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {-1, 0, 1800, 3600})
    void pickup_rechecksWindowAndReservation(int seconds) {
        asDonor(DONOR_ID);
        FoodLot lot = lot(LotStatus.RESERVED, FoodCategory.BAKERY);
        if (seconds == -1) lot.setPickupFrom(NOW.plusSeconds(1));
        else lot.setReservedUntil(NOW.minusSeconds(seconds));
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        var testedRequest = new PickupRequest(BigDecimal.TEN);
        assertThrows(
                com.example.foodrescue.common.ConflictException.class,
                () -> service.pickup(LOT_ID, testedRequest));
        verifyNoMoreInteractions(deliveryRepository, statusChanger);
    }

    @Test
    void confirm_repeatedDoesNotConsumeAnotherAttempt() {
        asCoordinator();
        Delivery d = delivery(lot(LotStatus.CONFIRMED, FoodCategory.BAKERY));
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(d));
        var testedRequest = new ConfirmationRequest("123456", BigDecimal.TEN);
        assertThrows(
                com.example.foodrescue.common.ConflictException.class,
                () -> service.confirm(LOT_ID, testedRequest));
        assertEquals(0, d.getFailedConfirmationAttempts());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void otherVolunteerCannotSeeCode() {
        asVolunteer(UUID.randomUUID());
        given(deliveryRepository.findByLotIdWithLot(LOT_ID))
                .willReturn(Optional.of(delivery(lot(LotStatus.DELIVERED, FoodCategory.BAKERY))));
        assertThrows(ForbiddenActionException.class, () -> service.getConfirmationCode(LOT_ID));
    }

    @Test
    void missingOrganizationPortFailsClosed() {
        asCoordinator();
        given(organizations.getIfAvailable()).willReturn(null);
        var testedRequest = new DestinationPointRequest(
                FUND_ID, "Пункт", "Київ", "09:00-18:00", Set.of(FoodCategory.BAKERY));
        assertThrows(
                com.example.foodrescue.common.BusinessRuleException.class,
                () ->
                        service.createDestinationPoint(testedRequest));
        verifyNoMoreInteractions(destinationPointRepository);
    }

    @Test
    void nullProfileDoesNotSeeDeliveries() {
        asVolunteer(null);
        assertEquals(List.of(), service.getDeliveries());
        verifyNoMoreInteractions(deliveryRepository);
    }

    @Test
    void expiredDeliveryPublishesFailedMetricOnlyOnActualTransition() {
        Delivery d = delivery(lot(LotStatus.PICKED_UP, FoodCategory.BAKERY));
        given(deliveryRepository.findStaleByLotStatus(any(), any())).willReturn(List.of(d), List.of());
        doAnswer(
                inv -> {
                    d.getLot().setStatus(LotStatus.FAILED);
                    return null;
                })
                .when(statusChanger)
                .transition(d.getLot(), LotStatus.FAILED, "Термін доставки минув");
        assertEquals(1, service.failStaleDeliveries());
        assertEquals(0, service.failStaleDeliveries());
        verify(eventPublisher, times(1))
                .publishEvent(any(com.example.foodrescue.common.DeliveryMetricsEvent.class));
        assertEquals(NOW, d.getFailedAt());
    }
    @Test
    void deliver_afterTransitDeadlineIsRejectedBeforeSchedulerRuns() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = lot(LotStatus.PICKED_UP, FoodCategory.BAKERY);
        Delivery delivery = new Delivery(UUID.randomUUID(), lot, VOLUNTEER_ID,
                NOW.minus(Duration.ofHours(6)).minusSeconds(1), BigDecimal.TEN, false);
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        assertThrows(com.example.foodrescue.common.ConflictException.class,
                () -> service.deliver(LOT_ID, new DeliveryRequest(POINT_ID)));
        verifyNoInteractions(destinationPointRepository, statusChanger, eventPublisher);
    }

    @Test
    void pickup_afterSoftTargetRecordsLatePickupWithinHardDeadline() {
        asDonor(DONOR_ID);
        FoodLot lot = lot(LotStatus.RESERVED, FoodCategory.BAKERY);
        lot.setPickupTargetAt(NOW.minusSeconds(1));
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(destinationPointRepository.findByIdWithCategories(POINT_ID))
                .willReturn(Optional.of(point(Set.of(FoodCategory.BAKERY))));
        service.pickup(LOT_ID, new PickupRequest(BigDecimal.TEN));
        ArgumentCaptor<Delivery> captor = ArgumentCaptor.forClass(Delivery.class);
        verify(deliveryRepository).save(captor.capture());
        assertTrue(captor.getValue().isLatePickup());
    }

    @Test
    void pickup_withoutAssignedPointDoesNotCreateDelivery() {
        asDonor(DONOR_ID);
        FoodLot lot = lot(LotStatus.RESERVED, FoodCategory.BAKERY);
        lot.clearDestination();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        var request = new PickupRequest(BigDecimal.TEN);
        assertThrows(ConflictException.class, () -> service.pickup(LOT_ID, request));
        verifyNoInteractions(deliveryRepository, statusChanger);
    }

    @Test
    void deliver_cannotReplaceAssignedPoint() {
        asVolunteer(VOLUNTEER_ID);
        Delivery delivery = delivery(lot(LotStatus.PICKED_UP, FoodCategory.BAKERY));
        given(deliveryRepository.findByLotIdWithLot(LOT_ID)).willReturn(Optional.of(delivery));
        var request = new DeliveryRequest(UUID.randomUUID());
        assertThrows(ConflictException.class, () -> service.deliver(LOT_ID, request));
        assertEquals(POINT_ID, delivery.getDestinationPoint().getId());
        verifyNoInteractions(statusChanger, eventPublisher, destinationPointRepository);
        verify(deliveryRepository, never()).save(any());
    }

    @Test
    void assignDestination_usesOnlyOwnCompatiblePoint() {
        asCoordinator();
        FoodLot lot = lot(LotStatus.PUBLISHED, FoodCategory.BAKERY);
        lot.clearDestination();
        var request = new DeliveryRequest(POINT_ID);
        given(destinationPointRepository.findForUpdate(POINT_ID))
                .willReturn(Optional.of(point(Set.of(FoodCategory.BAKERY))));
        given(lotRepository.findByIdWithItems(LOT_ID)).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR_ID)).willReturn(true);
        given(lotRepository.saveAndFlush(lot)).willReturn(lot);
        assertEquals(POINT_ID, service.assignDestination(LOT_ID, request).destinationPointId());
        assertEquals(LotStatus.PUBLISHED, lot.getStatus());
        assertThrows(ConflictException.class, () -> service.assignDestination(LOT_ID, request));
        verify(lotRepository, times(1)).saveAndFlush(lot);
    }

}

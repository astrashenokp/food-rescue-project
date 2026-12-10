package com.example.foodrescue.volunteer;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.InvalidLotStateException;
import com.example.foodrescue.common.LotNotFoundException;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.LotStatusChanger;
import com.example.foodrescue.common.NotFoundException;
import com.example.foodrescue.delivery.DeliveryOutcome;
import com.example.foodrescue.delivery.DestinationPoint;
import com.example.foodrescue.delivery.DestinationPointRepository;
import com.example.foodrescue.volunteer.internal.VolunteerIncidents;
import com.example.foodrescue.volunteer.internal.VolunteerProfile;
import com.example.foodrescue.volunteer.internal.VolunteerRepository;
import com.example.foodrescue.volunteer.internal.VolunteerServiceImpl;
import com.example.foodrescue.volunteer.internal.exception.DuplicateVolunteerException;
import com.example.foodrescue.volunteer.internal.exception.ReservationDeniedException;
import com.example.foodrescue.volunteer.internal.exception.VolunteerHasActiveLotsException;
import com.example.foodrescue.volunteer.internal.exception.VolunteerNotFoundException;
import com.example.foodrescue.volunteer.internal.strategy.RestrictedAccess;
import com.example.foodrescue.volunteer.internal.strategy.StandardAccess;
import com.example.foodrescue.volunteer.internal.strategy.TrustedAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class VolunteerServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-09-20T12:00:00Z");
    private static final UUID VOLUNTEER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final UUID LOT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID POINT_ID = UUID.fromString("00000000-0000-0000-0000-0000000000c1");

    @Mock
    private VolunteerRepository volunteerRepository;

    @Mock
    private LotRepository lotRepository;

    @Mock
    private LotStatusChanger statusChanger;

    @Mock
    private DestinationPointRepository destinationPointRepository;

    @Mock
    private CurrentUser currentUser;

    @Mock
    private VolunteerIncidents incidents;

    private VolunteerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new VolunteerServiceImpl(
                volunteerRepository,
                lotRepository,
                statusChanger,
                destinationPointRepository,
                List.of(new TrustedAccess(), new StandardAccess(), new RestrictedAccess()),
                Clock.fixed(NOW, ZoneOffset.UTC),
                currentUser,
                incidents);
    }

    private void asVolunteer(UUID profileId) {
        given(currentUser.profileId()).willReturn(profileId);
    }

    private VolunteerProfile volunteer(int completed, int latePickups, int noShows) {
        VolunteerProfile v = new VolunteerProfile(VOLUNTEER_ID);
        v.setFullName("Тест Волонтер");
        v.setEmail("test@example.com");
        v.setPhone("+380501234567");
        v.setTransportType(TransportType.CAR);
        v.setActivityZone("Київ");
        ReflectionTestUtils.setField(v, "completedDeliveries", completed);
        ReflectionTestUtils.setField(v, "latePickups", latePickups);
        v.setNoShows(noShows);
        return v;
    }

    private VolunteerProfile trustedVolunteer() {
        return volunteer(10, 0, 0);
    }

    private VolunteerProfile standardVolunteer() {
        return volunteer(8, 1, 1);
    }

    private VolunteerProfile restrictedVolunteer() {
        return volunteer(5, 0, 4);
    }

    private FoodLot publishedLot(FoodCategory category, BigDecimal weight, Instant publishedAt) {
        FoodLot lot = new FoodLot(LOT_ID);
        lot.setCategory(category);
        lot.setTotalWeightKg(weight);
        lot.setStatus(LotStatus.PUBLISHED);
        lot.setPublishedAt(publishedAt);
        lot.setDonorOrgId(UUID.randomUUID());
        lot.setPickupFrom(NOW);
        lot.setPickupTo(NOW.plus(2, ChronoUnit.HOURS));
        return lot;
    }

    private FoodLot reservedLot() {
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        lot.setStatus(LotStatus.RESERVED);
        lot.setReservedByVolunteerId(VOLUNTEER_ID);
        lot.setReservedUntil(NOW.plus(30, ChronoUnit.MINUTES));
        return lot;
    }

    @Test
    void create_validRequest_savesAndReturnsResponse() {
        given(volunteerRepository.existsByEmail("new@example.com")).willReturn(false);
        given(volunteerRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        VolunteerRequest request = new VolunteerRequest(
                "Новий Волонтер", "new@example.com", "+380509876543", TransportType.BIKE, "Львів");
        VolunteerResponse response = service.create(request);

        assertNotNull(response.id());
        assertEquals("Новий Волонтер", response.fullName());
        assertEquals("new@example.com", response.email());
        assertEquals(TransportType.BIKE, response.transportType());
        verify(volunteerRepository).existsByEmail("new@example.com");
        verify(volunteerRepository).save(any());
        verifyNoMoreInteractions(volunteerRepository);
        verifyNoInteractions(lotRepository, statusChanger, destinationPointRepository);
    }

    @Test
    void create_duplicateEmail_throwsDuplicateVolunteerException() {
        given(volunteerRepository.existsByEmail("dup@example.com")).willReturn(true);

        VolunteerRequest request = new VolunteerRequest(
                "Дубль", "dup@example.com", "+380501111111", TransportType.CAR, "Київ");

        assertThrows(DuplicateVolunteerException.class, () -> service.create(request));

        verify(volunteerRepository).existsByEmail("dup@example.com");
        verify(volunteerRepository, never()).save(any());
        verifyNoMoreInteractions(volunteerRepository);
        verifyNoInteractions(lotRepository, statusChanger, destinationPointRepository);
    }

    @Test
    void getById_existingVolunteer_returnsResponse() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));

        VolunteerResponse response = service.getById(VOLUNTEER_ID);

        assertEquals(VOLUNTEER_ID, response.id());
        assertEquals("Тест Волонтер", response.fullName());
        verify(volunteerRepository).findByIdWithPoints(VOLUNTEER_ID);
        verifyNoMoreInteractions(volunteerRepository);
        verifyNoInteractions(lotRepository, statusChanger, destinationPointRepository);
    }

    @Test
    void getById_unknownVolunteer_throwsNotFoundException() {
        asVolunteer(VOLUNTEER_ID);
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.empty());

        assertThrows(VolunteerNotFoundException.class, () -> service.getById(VOLUNTEER_ID));

        verify(volunteerRepository).findByIdWithPoints(VOLUNTEER_ID);
        verifyNoMoreInteractions(volunteerRepository);
        verifyNoInteractions(lotRepository, statusChanger, destinationPointRepository);
    }

    @Test
    void getAll_returnsAllVolunteers() {
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findAllWithPoints()).willReturn(List.of(v));

        List<VolunteerResponse> result = service.getAll();

        assertEquals(1, result.size());
        assertEquals("Тест Волонтер", result.get(0).fullName());
        verify(volunteerRepository).findAllWithPoints();
        verifyNoMoreInteractions(volunteerRepository);
    }

    @Test
    void update_validRequest_updatesAndReturnsResponse() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(volunteerRepository.existsByEmailAndIdNot("updated@example.com", VOLUNTEER_ID)).willReturn(false);
        given(volunteerRepository.save(v)).willReturn(v);

        VolunteerRequest request = new VolunteerRequest(
                "Оновлений", "updated@example.com", "+380507777777", TransportType.BIKE, "Одеса");
        VolunteerResponse response = service.update(VOLUNTEER_ID, request);

        assertEquals("Оновлений", response.fullName());
        assertEquals("updated@example.com", response.email());
        verify(volunteerRepository).findByIdWithPoints(VOLUNTEER_ID);
        verify(volunteerRepository).existsByEmailAndIdNot("updated@example.com", VOLUNTEER_ID);
        verify(volunteerRepository).save(v);
    }

    @Test
    void update_duplicateEmail_throwsDuplicateVolunteerException() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(volunteerRepository.existsByEmailAndIdNot("taken@example.com", VOLUNTEER_ID)).willReturn(true);

        VolunteerRequest request = new VolunteerRequest(
                "Тест", "taken@example.com", "+380501234567", TransportType.CAR, "Київ");

        assertThrows(DuplicateVolunteerException.class, () -> service.update(VOLUNTEER_ID, request));

        verify(volunteerRepository, never()).save(any());
    }

    @Test
    void update_unknownVolunteer_throwsNotFoundException() {
        asVolunteer(VOLUNTEER_ID);
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.empty());

        VolunteerRequest request = new VolunteerRequest(
                "Тест", "test@example.com", "+380501234567", TransportType.CAR, "Київ");

        assertThrows(VolunteerNotFoundException.class, () -> service.update(VOLUNTEER_ID, request));
    }

    @Test
    void delete_noActiveLots_deletesVolunteer() {
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.existsByReservedByVolunteerIdAndStatusIn(
                eq(VOLUNTEER_ID), any())).willReturn(false);

        service.delete(VOLUNTEER_ID);

        verify(volunteerRepository).delete(v);
    }

    @Test
    void delete_hasActiveLots_throwsConflict() {
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.existsByReservedByVolunteerIdAndStatusIn(
                VOLUNTEER_ID, EnumSet.of(LotStatus.RESERVED, LotStatus.PICKED_UP))).willReturn(true);

        assertThrows(VolunteerHasActiveLotsException.class, () -> service.delete(VOLUNTEER_ID));

        verify(volunteerRepository, never()).delete(any());
    }

    @Test
    void delete_unknownVolunteer_throwsNotFoundException() {
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.empty());

        assertThrows(VolunteerNotFoundException.class, () -> service.delete(VOLUNTEER_ID));
    }

    @Test
    void reserve_trustedVolunteer_reservesSuccessfully() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        VolunteerProfile v = trustedVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.saveAndFlush(lot)).willReturn(lot);

        service.reserve(LOT_ID);

        assertEquals(VOLUNTEER_ID, lot.getReservedByVolunteerId());
        assertEquals(NOW.plus(30, ChronoUnit.MINUTES), lot.getReservedUntil());
        verify(statusChanger).transition(lot, LotStatus.RESERVED, "Зарезервовано");
        verify(lotRepository).findById(LOT_ID);
        verify(lotRepository).saveAndFlush(lot);
        verify(volunteerRepository).findForUpdate(VOLUNTEER_ID);
        verifyNoMoreInteractions(lotRepository, volunteerRepository, statusChanger);
    }

    @Test
    void reserve_restrictedVolunteerOnBakery_reservesSuccessfully() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        VolunteerProfile v = restrictedVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.saveAndFlush(lot)).willReturn(lot);

        service.reserve(LOT_ID);

        assertEquals(VOLUNTEER_ID, lot.getReservedByVolunteerId());
        verify(statusChanger).transition(lot, LotStatus.RESERVED, "Зарезервовано");
    }

    @Test
    void reserve_restrictedVolunteerOnPreparedMeal_throwsDenied() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.PREPARED_MEAL, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        VolunteerProfile v = restrictedVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));

        assertThrows(ReservationDeniedException.class,
                () -> service.reserve(LOT_ID));

        verify(lotRepository, never()).saveAndFlush(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void reserve_standardVolunteerBigLotInEarlyWindow_throwsDenied() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(5, ChronoUnit.MINUTES));
        VolunteerProfile v = standardVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));

        assertThrows(ReservationDeniedException.class,
                () -> service.reserve(LOT_ID));

        verify(lotRepository, never()).saveAndFlush(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void reserve_standardVolunteerBigLotAfterEarlyWindow_reservesSuccessfully() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(15, ChronoUnit.MINUTES));
        VolunteerProfile v = standardVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.saveAndFlush(lot)).willReturn(lot);

        service.reserve(LOT_ID);

        assertEquals(VOLUNTEER_ID, lot.getReservedByVolunteerId());
        verify(statusChanger).transition(lot, LotStatus.RESERVED, "Зарезервовано");
    }

    @Test
    void reserve_trustedVolunteerBigLotInEarlyWindow_reservesSuccessfully() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(25), NOW.minus(5, ChronoUnit.MINUTES));
        VolunteerProfile v = trustedVolunteer();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(lotRepository.saveAndFlush(lot)).willReturn(lot);

        service.reserve(LOT_ID);

        assertEquals(VOLUNTEER_ID, lot.getReservedByVolunteerId());
        verify(statusChanger).transition(lot, LotStatus.RESERVED, "Зарезервовано");
    }

    @Test
    void reserve_lotNotFound_throwsLotNotFoundException() {
        asVolunteer(VOLUNTEER_ID);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class,
                () -> service.reserve(LOT_ID));

        verifyNoInteractions(volunteerRepository, statusChanger);
    }

    @Test
    void reserve_volunteerNotFound_throwsVolunteerNotFoundException() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(volunteerRepository.findForUpdate(VOLUNTEER_ID)).willReturn(Optional.empty());

        assertThrows(VolunteerNotFoundException.class,
                () -> service.reserve(LOT_ID));

        verify(lotRepository, never()).saveAndFlush(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void reserve_draftLot_doesNotSaveOrSetFields() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        lot.setStatus(LotStatus.DRAFT);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        assertThrows(InvalidLotStateException.class, () -> service.reserve(LOT_ID));

        assertNull(lot.getReservedByVolunteerId());
        verify(lotRepository, never()).saveAndFlush(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void reserve_userWithoutProfile_throwsForbidden() {
        asVolunteer(null);

        assertThrows(ForbiddenActionException.class, () -> service.reserve(LOT_ID));

        verifyNoInteractions(lotRepository, volunteerRepository, statusChanger);
    }

    @Test
    void cancelReservation_reservedLot_clearsReservationAndSaves() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = reservedLot();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));
        given(lotRepository.save(lot)).willReturn(lot);

        service.cancelReservation(LOT_ID);

        assertNull(lot.getReservedByVolunteerId());
        assertNull(lot.getReservedUntil());
        verify(statusChanger).transition(lot, LotStatus.PUBLISHED, "Резерв скасовано");
        verify(lotRepository).save(lot);
        verifyNoInteractions(volunteerRepository);
    }

    @Test
    void cancelReservation_lotNotFound_throwsLotNotFoundException() {
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class, () -> service.cancelReservation(LOT_ID));

        verifyNoInteractions(volunteerRepository, statusChanger);
    }

    @Test
    void cancelReservation_publishedLot_throwsInvalidStateAndDoesNotSave() {
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        assertThrows(InvalidLotStateException.class, () -> service.cancelReservation(LOT_ID));

        verify(lotRepository, never()).save(any());
        verifyNoInteractions(volunteerRepository, statusChanger, currentUser);
    }

    @Test
    void cancelReservation_draftLot_throwsInvalidStateAndKeepsDraft() {
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW.minus(1, ChronoUnit.HOURS));
        lot.setStatus(LotStatus.DRAFT);
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        assertThrows(InvalidLotStateException.class, () -> service.cancelReservation(LOT_ID));

        assertEquals(LotStatus.DRAFT, lot.getStatus());
        verify(lotRepository, never()).save(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void cancelReservation_otherVolunteer_throwsForbiddenAndKeepsReservation() {
        asVolunteer(UUID.randomUUID());
        FoodLot lot = reservedLot();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        assertThrows(ForbiddenActionException.class, () -> service.cancelReservation(LOT_ID));

        assertEquals(VOLUNTEER_ID, lot.getReservedByVolunteerId());
        verify(lotRepository, never()).save(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void cancelReservation_userWithoutProfile_throwsForbidden() {
        asVolunteer(null);
        FoodLot lot = reservedLot();
        given(lotRepository.findById(LOT_ID)).willReturn(Optional.of(lot));

        assertThrows(ForbiddenActionException.class, () -> service.cancelReservation(LOT_ID));

        verify(lotRepository, never()).save(any());
        verifyNoInteractions(statusChanger);
    }

    @Test
    void recordOutcome_confirmed_callsIncrementCompleted() {
        given(volunteerRepository.existsById(VOLUNTEER_ID)).willReturn(true);

        service.recordOutcome(VOLUNTEER_ID, DeliveryOutcome.CONFIRMED, false);

        verify(volunteerRepository).incrementCompleted(VOLUNTEER_ID);
        verify(volunteerRepository, never()).incrementNoShows(any());
        verify(volunteerRepository, never()).incrementLatePickups(any());
    }

    @Test
    void recordOutcome_disputed_callsIncrementNoShows() {
        given(volunteerRepository.existsById(VOLUNTEER_ID)).willReturn(true);

        service.recordOutcome(VOLUNTEER_ID, DeliveryOutcome.DISPUTED, false);

        verify(volunteerRepository).incrementNoShows(VOLUNTEER_ID);
        verify(volunteerRepository, never()).incrementCompleted(any());
        verify(volunteerRepository, never()).incrementLatePickups(any());
    }

    @Test
    void recordOutcome_latePickup_callsIncrementLatePickups() {
        given(volunteerRepository.existsById(VOLUNTEER_ID)).willReturn(true);

        service.recordOutcome(VOLUNTEER_ID, DeliveryOutcome.CONFIRMED, true);

        verify(volunteerRepository).incrementCompleted(VOLUNTEER_ID);
        verify(volunteerRepository).incrementLatePickups(VOLUNTEER_ID);
    }

    @Test
    void recordOutcome_volunteerNotFound_throwsNotFound() {
        given(volunteerRepository.existsById(VOLUNTEER_ID)).willReturn(false);

        assertThrows(VolunteerNotFoundException.class,
                () -> service.recordOutcome(VOLUNTEER_ID, DeliveryOutcome.CONFIRMED, false));

        verify(volunteerRepository, never()).incrementCompleted(any());
        verify(volunteerRepository, never()).incrementNoShows(any());
    }

    @Test
    void addPreferredPoint_validData_addsPointAndReturnsResponse() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        DestinationPoint point = new DestinationPoint(
                POINT_ID, UUID.randomUUID(), "Центр допомоги",
                "вул. Хрещатик, 1", "09:00-18:00", Set.of());
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(destinationPointRepository.findById(POINT_ID)).willReturn(Optional.of(point));
        given(volunteerRepository.save(v)).willReturn(v);

        PreferredPointResponse response = service.addPreferredPoint(VOLUNTEER_ID, POINT_ID);

        assertEquals(POINT_ID, response.id());
        assertEquals("Центр допомоги", response.name());
        assertTrue(v.getPreferredPoints().contains(point));
        verify(volunteerRepository).save(v);
    }

    @Test
    void addPreferredPoint_volunteerNotFound_throwsNotFound() {
        asVolunteer(VOLUNTEER_ID);
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.empty());

        assertThrows(VolunteerNotFoundException.class,
                () -> service.addPreferredPoint(VOLUNTEER_ID, POINT_ID));

        verifyNoInteractions(destinationPointRepository);
    }

    @Test
    void addPreferredPoint_pointNotFound_throwsNotFound() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(destinationPointRepository.findById(POINT_ID)).willReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> service.addPreferredPoint(VOLUNTEER_ID, POINT_ID));

        verify(volunteerRepository, never()).save(any());
    }

    @Test
    void removePreferredPoint_existingPoint_removesIt() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        DestinationPoint point = new DestinationPoint(
                POINT_ID, UUID.randomUUID(), "Центр допомоги",
                "вул. Хрещатик, 1", "09:00-18:00", Set.of());
        v.getPreferredPoints().add(point);
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));
        given(volunteerRepository.save(v)).willReturn(v);

        service.removePreferredPoint(VOLUNTEER_ID, POINT_ID);

        assertTrue(v.getPreferredPoints().isEmpty());
        verify(volunteerRepository).save(v);
    }

    @Test
    void removePreferredPoint_pointNotInList_throwsNotFound() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));

        assertThrows(NotFoundException.class,
                () -> service.removePreferredPoint(VOLUNTEER_ID, POINT_ID));

        verify(volunteerRepository, never()).save(any());
    }

    @Test
    void getPreferredPoints_returnsPointsList() {
        asVolunteer(VOLUNTEER_ID);
        VolunteerProfile v = trustedVolunteer();
        DestinationPoint point = new DestinationPoint(
                POINT_ID, UUID.randomUUID(), "Центр допомоги",
                "вул. Хрещатик, 1", "09:00-18:00", Set.of());
        v.getPreferredPoints().add(point);
        given(volunteerRepository.findByIdWithPoints(VOLUNTEER_ID)).willReturn(Optional.of(v));

        List<PreferredPointResponse> result = service.getPreferredPoints(VOLUNTEER_ID);

        assertEquals(1, result.size());
        assertEquals("Центр допомоги", result.get(0).name());
    }

    @Test
    void getAvailableLots_returnsPublishedLots() {
        asVolunteer(VOLUNTEER_ID);
        given(volunteerRepository.findById(VOLUNTEER_ID)).willReturn(Optional.of(trustedVolunteer()));
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW);
        given(lotRepository.findAllByStatusWithItems(LotStatus.PUBLISHED)).willReturn(List.of(lot));

        List<LotResponse> result = service.getAvailableLots();

        assertEquals(1, result.size());
        assertEquals(LOT_ID, result.get(0).id());
        assertEquals(LotStatus.PUBLISHED, result.get(0).status());
    }

    @Test
    void getReservations_returnsReservedLots() {
        asVolunteer(VOLUNTEER_ID);
        FoodLot lot = publishedLot(FoodCategory.BAKERY, BigDecimal.valueOf(5), NOW);
        lot.setStatus(LotStatus.RESERVED);
        lot.setReservedByVolunteerId(VOLUNTEER_ID);
        lot.setReservedUntil(NOW.plusSeconds(60));
        given(lotRepository.findAllByStatusWithItems(LotStatus.RESERVED)).willReturn(List.of(lot));

        List<LotResponse> result = service.getReservations();

        assertEquals(1, result.size());
        assertEquals(VOLUNTEER_ID, result.get(0).reservedByVolunteerId());
    }
}

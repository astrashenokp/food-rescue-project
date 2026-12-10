package com.example.foodrescue.lot;

import com.example.foodrescue.common.*;
import com.example.foodrescue.lot.internal.LotAccess;
import com.example.foodrescue.lot.internal.LotServiceImpl;
import com.example.foodrescue.lot.internal.ModerationPolicy;
import com.example.foodrescue.lot.internal.exception.DonorNotVerifiedException;
import com.example.foodrescue.lot.internal.exception.InvalidPickupWindowException;
import com.example.foodrescue.lot.internal.exception.LotNotDraftException;
import com.example.foodrescue.lot.internal.strategy.BakeryPickupWindow;
import com.example.foodrescue.lot.internal.strategy.GroceryPickupWindow;
import com.example.foodrescue.lot.internal.strategy.PreparedMealPickupWindow;
import com.example.foodrescue.lot.internal.strategy.VegetablesPickupWindow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LotServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-09-20T12:00:00Z");
    private static final UUID DONOR = UUID.fromString("00000000-0000-0000-0000-00000000d001");
    private static final UUID OTHER_DONOR = UUID.fromString("00000000-0000-0000-0000-00000000d002");

    @Mock
    private LotRepository lotRepository;

    @Mock
    private LotStatusChanger statusChanger;

    @Mock
    private LotAccess lotAccess;

    @Mock
    private OrganizationAccess organizationAccess;

    @Mock
    private ModerationPolicy moderationPolicy;

    private LotServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new LotServiceImpl(
                lotRepository,
                statusChanger,
                lotAccess,
                organizationAccess,
                moderationPolicy,
                List.of(new PreparedMealPickupWindow(), new BakeryPickupWindow(),
                        new VegetablesPickupWindow(), new GroceryPickupWindow()),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private LotRequest request(FoodCategory category, Instant from, Instant to) {
        return new LotRequest(
                DONOR,
                "Хліб і випічка",
                category,
                List.of(new FoodItemRequest("Хліб", BigDecimal.valueOf(5), ItemUnit.KG, null)),
                BigDecimal.valueOf(5),
                StorageCondition.ROOM,
                "вул. Хлібна, 1",
                from,
                to, null, null);
    }

    private LotRequest validRequest() {
        Instant from = NOW.plus(2, ChronoUnit.HOURS);
        return request(FoodCategory.BAKERY, from, from.plus(2, ChronoUnit.HOURS));
    }

    private FoodLot lot(LotStatus status) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(DONOR);
        lot.setCategory(FoodCategory.BAKERY);
        lot.setTitle("Старий заголовок");
        lot.setCreatedAt(NOW.minus(1, ChronoUnit.DAYS));
        lot.setPickupFrom(NOW.plus(1, ChronoUnit.HOURS));
        lot.setPickupTo(NOW.plus(2, ChronoUnit.HOURS));
        lot.setStatus(status);
        lot.addItem(new FoodItem("Старий хліб", BigDecimal.ONE, ItemUnit.KG, null));
        return lot;
    }

    private FoodLot otherLot(UUID donor, FoodCategory category, LotStatus status) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(donor);
        lot.setCategory(category);
        lot.setStatus(status);
        return lot;
    }

    private void givenLotWithItems(FoodLot lot) {
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(lotRepository.save(lot)).willReturn(lot);
    }

    @Test
    void create_validRequest_savesDraftLot() {
        given(lotRepository.save(any(FoodLot.class))).willAnswer(invocation -> invocation.getArgument(0));

        LotResponse created = service.create(validRequest());

        assertNotNull(created.id());
        assertEquals(LotStatus.DRAFT, created.status());
        assertEquals(NOW, created.createdAt());
        assertNull(created.publishedAt());
        assertEquals("Хліб і випічка", created.title());
        assertEquals(FoodCategory.BAKERY, created.category());
        assertEquals(1, created.items().size());
        assertEquals("Хліб", created.items().getFirst().name());
        assertEquals(DONOR, created.donorOrgId());
        verify(lotAccess).requireOwnOrganization(DONOR);
        verify(lotRepository).save(any(FoodLot.class));
        verify(statusChanger).recordCreation(any(FoodLot.class), eq("Лот створено"));
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void create_foreignOrganization_throwsForbiddenAndDoesNotSave() {
        doThrow(new ForbiddenActionException("чужа організація")).when(lotAccess).requireOwnOrganization(DONOR);

        var testedRequest = validRequest();
        assertThrows(ForbiddenActionException.class, () -> service.create(testedRequest));

        verifyNoInteractions(lotRepository, statusChanger);
    }

    @Test
    void create_withCoordinates_storesThemOnTheLot() {
        given(lotRepository.save(any(FoodLot.class))).willAnswer(invocation -> invocation.getArgument(0));
        Instant from = NOW.plus(2, ChronoUnit.HOURS);
        LotRequest request = new LotRequest(DONOR, "Хліб і випічка", FoodCategory.BAKERY,
                List.of(new FoodItemRequest("Хліб", BigDecimal.valueOf(5), ItemUnit.KG, null)),
                BigDecimal.valueOf(5), StorageCondition.ROOM, "вул. Хлібна, 1",
                from, from.plus(2, ChronoUnit.HOURS), 50.45, 30.52);

        LotResponse created = service.create(request);

        assertEquals(50.45, created.pickupLatitude());
        assertEquals(30.52, created.pickupLongitude());
    }

    @Test
    void create_onlyOneCoordinate_throwsBusinessRuleAndDoesNotSave() {
        Instant from = NOW.plus(2, ChronoUnit.HOURS);
        LotRequest request = new LotRequest(DONOR, "Хліб і випічка", FoodCategory.BAKERY,
                List.of(new FoodItemRequest("Хліб", BigDecimal.valueOf(5), ItemUnit.KG, null)),
                BigDecimal.valueOf(5), StorageCondition.ROOM, "вул. Хлібна, 1",
                from, from.plus(2, ChronoUnit.HOURS), 50.45, null);

        assertThrows(BusinessRuleException.class, () -> service.create(request));

        verify(lotRepository, never()).save(any());
    }

    @Test
    void create_pickupToNotAfterPickupFrom_throwsAndDoesNotSave() {
        Instant from = NOW.plus(2, ChronoUnit.HOURS);

        var testedRequest = request(FoodCategory.BAKERY, from, from);
        assertThrows(InvalidPickupWindowException.class,
                () -> service.create(testedRequest));

        verify(lotRepository, never()).save(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void create_pickupFromNotInFuture_throwsAndDoesNotSave() {
        var testedRequest = request(FoodCategory.BAKERY, NOW, NOW.plus(3, ChronoUnit.HOURS));
        assertThrows(InvalidPickupWindowException.class,
                () -> service.create(testedRequest));

        verify(lotRepository, never()).save(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @ParameterizedTest
    @CsvSource({"PREPARED_MEAL,45", "BAKERY,60", "VEGETABLES,90", "GROCERY,120"})
    void create_windowShorterThanCategoryMinimum_throwsAndDoesNotSave(FoodCategory category, int minMinutes) {
        Instant from = NOW.plus(1, ChronoUnit.HOURS);

        var testedRequest = request(category, from, from.plus(minMinutes - 1, ChronoUnit.MINUTES));
        assertThrows(InvalidPickupWindowException.class,
                () -> service.create(testedRequest));

        verify(lotRepository, never()).save(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @ParameterizedTest
    @CsvSource({"PREPARED_MEAL,45", "BAKERY,60", "VEGETABLES,90", "GROCERY,120"})
    void create_windowEqualToCategoryMinimum_isAccepted(FoodCategory category, int minMinutes) {
        given(lotRepository.save(any(FoodLot.class))).willAnswer(invocation -> invocation.getArgument(0));
        Instant from = NOW.plus(1, ChronoUnit.HOURS);

        LotResponse created = service.create(request(category, from, from.plus(minMinutes, ChronoUnit.MINUTES)));

        assertEquals(category, created.category());
        verify(lotRepository).save(any(FoodLot.class));
        verify(statusChanger).recordCreation(any(FoodLot.class), eq("Лот створено"));
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void findAll_withoutStatus_readsAllLotsWithItemsInOneCall() {
        FoodLot draft = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.DRAFT);
        FoodLot published = otherLot(DONOR, FoodCategory.GROCERY, LotStatus.PUBLISHED);
        given(lotRepository.findAllWithItems()).willReturn(List.of(draft, published));
        given(lotAccess.canView(any(FoodLot.class))).willReturn(true);

        List<LotResponse> result = service.findAll(null, null, null);

        assertEquals(2, result.size());
        verify(lotRepository).findAllWithItems();
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void findAll_withStatus_readsOnlyThatStatusWithItems() {
        FoodLot published = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.PUBLISHED);
        given(lotRepository.findAllByStatusWithItems(LotStatus.PUBLISHED)).willReturn(List.of(published));
        given(lotAccess.canView(any(FoodLot.class))).willReturn(true);

        List<LotResponse> result = service.findAll(LotStatus.PUBLISHED, null, null);

        assertEquals(1, result.size());
        assertEquals(LotStatus.PUBLISHED, result.getFirst().status());
        verify(lotRepository).findAllByStatusWithItems(LotStatus.PUBLISHED);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void findAll_categoryAndDonorFilters_areAppliedToFetchedLots() {
        FoodLot bakery = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.PUBLISHED);
        FoodLot grocery = otherLot(DONOR, FoodCategory.GROCERY, LotStatus.PUBLISHED);
        FoodLot otherDonorBakery = otherLot(OTHER_DONOR, FoodCategory.BAKERY, LotStatus.PUBLISHED);
        given(lotRepository.findAllWithItems()).willReturn(List.of(bakery, grocery, otherDonorBakery));
        given(lotAccess.canView(any(FoodLot.class))).willReturn(true);

        assertEquals(List.of(bakery.getId()),
                service.findAll(null, FoodCategory.BAKERY, DONOR).stream().map(LotResponse::id).toList());
        assertEquals(List.of(grocery.getId()),
                service.findAll(null, FoodCategory.GROCERY, null).stream().map(LotResponse::id).toList());
        assertEquals(List.of(otherDonorBakery.getId()),
                service.findAll(null, null, OTHER_DONOR).stream().map(LotResponse::id).toList());

        verify(lotRepository, times(3)).findAllWithItems();
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void findAll_lotsNotVisibleToTheCaller_areExcluded() {
        FoodLot own = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.DRAFT);
        FoodLot foreign = otherLot(OTHER_DONOR, FoodCategory.BAKERY, LotStatus.DRAFT);
        given(lotRepository.findAllWithItems()).willReturn(List.of(own, foreign));
        given(lotAccess.canView(own)).willReturn(true);
        given(lotAccess.canView(foreign)).willReturn(false);

        List<LotResponse> result = service.findAll(null, null, OTHER_DONOR);

        assertEquals(0, result.size());
        assertEquals(List.of(own.getId()),
                service.findAll(null, null, null).stream().map(LotResponse::id).toList());
    }

    @Test
    void findAll_asDonor_readsOnlyLotsOfTheOwnOrganizationIgnoringClientFilter() {
        FoodLot own = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.PUBLISHED);
        FoodLot ownDraft = otherLot(DONOR, FoodCategory.BAKERY, LotStatus.DRAFT);
        given(lotAccess.hasRole("DONOR")).willReturn(true);
        given(lotAccess.profileId()).willReturn(DONOR);
        given(lotAccess.canView(any(FoodLot.class))).willReturn(true);
        given(lotRepository.findAllByDonorOrgIdWithItems(DONOR)).willReturn(List.of(own, ownDraft));

        List<LotResponse> result = service.findAll(LotStatus.PUBLISHED, null, OTHER_DONOR);

        assertEquals(0, result.size());
        assertEquals(List.of(own.getId()),
                service.findAll(LotStatus.PUBLISHED, null, null).stream().map(LotResponse::id).toList());
        verify(lotRepository, never()).findAllWithItems();
        verify(lotRepository, never()).findAllByStatusWithItems(any());
    }

    @Test
    void findAll_asDonorWithoutOrganization_returnsEmptyList() {
        given(lotAccess.hasRole("DONOR")).willReturn(true);
        given(lotAccess.profileId()).willReturn(null);

        assertEquals(0, service.findAll(null, null, null).size());

        verifyNoInteractions(lotRepository);
    }

    @Test
    void getById_lotOfAnotherOrganization_throwsForbidden() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("немає доступу")).when(lotAccess).requireView(lot);

        var testedLotId = lot.getId();
        assertThrows(ForbiddenActionException.class, () -> service.getById(testedLotId));
    }

    @Test
    void getById_existingLot_returnsResponseWithItems() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));

        LotResponse result = service.getById(lot.getId());

        assertEquals(lot.getId(), result.id());
        assertEquals(1, result.items().size());
        verify(lotRepository).findByIdWithItems(lot.getId());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void getById_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findByIdWithItems(id)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class, () -> service.getById(id));

        verify(lotRepository).findByIdWithItems(id);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void update_draftLot_replacesFieldsAndItemsAndKeepsStatus() {
        FoodLot lot = lot(LotStatus.DRAFT);
        givenLotWithItems(lot);

        LotResponse updated = service.update(lot.getId(), validRequest());

        assertEquals("Хліб і випічка", updated.title());
        assertEquals(LotStatus.DRAFT, updated.status());
        assertEquals(NOW.minus(1, ChronoUnit.DAYS), updated.createdAt());
        assertEquals(1, updated.items().size());
        assertEquals("Хліб", updated.items().getFirst().name());
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void update_lotOfAnotherOrganization_throwsForbiddenAndDoesNotSave() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("чужий лот")).when(lotAccess).requireOwner(lot);

        var testedLotId = lot.getId();
        var testedRequest = validRequest();
        assertThrows(ForbiddenActionException.class, () -> service.update(testedLotId, testedRequest));

        assertEquals("Старий заголовок", lot.getTitle());
        verify(lotRepository, never()).save(any());
    }

    @Test
    void update_requestWithAnotherDonorOrganization_throwsForbiddenAndKeepsDonor() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("чужа організація")).when(lotAccess).requireOwnOrganization(DONOR);

        var testedLotId = lot.getId();
        var testedRequest = validRequest();
        assertThrows(ForbiddenActionException.class, () -> service.update(testedLotId, testedRequest));

        assertEquals(DONOR, lot.getDonorOrgId());
        verify(lotRepository, never()).save(any());
    }

    @Test
    void update_lotNotDraft_throwsLotNotDraftAndDoesNotSave() {
        FoodLot lot = lot(LotStatus.PUBLISHED);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));

        var testedLotId = lot.getId();
        var testedRequest = validRequest();
        assertThrows(LotNotDraftException.class, () -> service.update(testedLotId, testedRequest));

        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository, never()).save(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void update_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findByIdWithItems(id)).willReturn(Optional.empty());

        var testedRequest = validRequest();
        assertThrows(LotNotFoundException.class, () -> service.update(id, testedRequest));

        verify(lotRepository).findByIdWithItems(id);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void update_invalidPickupWindow_throwsAndDoesNotSave() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        Instant from = NOW.plus(2, ChronoUnit.HOURS);

        var testedLotId = lot.getId();
        var testedRequest = request(FoodCategory.BAKERY, from, from.plus(10, ChronoUnit.MINUTES));
        assertThrows(InvalidPickupWindowException.class,
                () -> service.update(testedLotId, testedRequest));

        assertEquals("Старий заголовок", lot.getTitle());
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository, never()).save(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void delete_draftLot_deletesIt() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findById(lot.getId())).willReturn(Optional.of(lot));

        service.delete(lot.getId());

        verify(lotRepository).findById(lot.getId());
        verify(lotRepository).delete(lot);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void delete_lotOfAnotherOrganization_throwsForbiddenAndDoesNotDelete() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findById(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("чужий лот")).when(lotAccess).requireOwner(lot);

        var testedLotId = lot.getId();
        assertThrows(ForbiddenActionException.class, () -> service.delete(testedLotId));

        verify(lotRepository, never()).delete(any());
    }

    @ParameterizedTest
    @CsvSource({"PENDING_MODERATION", "PUBLISHED", "RESERVED", "CANCELLED", "CONFIRMED"})
    void delete_lotNotDraft_throwsLotNotDraftAndDoesNotDelete(LotStatus status) {
        FoodLot lot = lot(status);
        given(lotRepository.findById(lot.getId())).willReturn(Optional.of(lot));

        var testedLotId = lot.getId();
        assertThrows(LotNotDraftException.class, () -> service.delete(testedLotId));

        verify(lotRepository).findById(lot.getId());
        verify(lotRepository, never()).delete(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void delete_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findById(id)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class, () -> service.delete(id));

        verify(lotRepository).findById(id);
        verify(lotRepository, never()).delete(any());
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void publish_verifiedRegularDonor_publishesAndSetsPublishedAt() {
        FoodLot lot = lot(LotStatus.DRAFT);
        givenLotWithItems(lot);
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        given(moderationPolicy.requiresModeration(DONOR)).willReturn(false);

        LotResponse published = service.publish(lot.getId());

        assertEquals(NOW, published.publishedAt());
        verify(lotAccess).requireOwner(lot);
        verify(statusChanger).transition(lot, LotStatus.PUBLISHED, "Публікація лоту");
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void publish_donorRequiringModeration_goesToModerationWithoutPublishedAt() {
        FoodLot lot = lot(LotStatus.DRAFT);
        givenLotWithItems(lot);
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        given(moderationPolicy.requiresModeration(DONOR)).willReturn(true);

        LotResponse result = service.publish(lot.getId());

        assertNull(result.publishedAt());
        verify(statusChanger).transition(lot, LotStatus.PENDING_MODERATION, "Публікація лоту");
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void publish_notVerifiedDonor_throwsAndDoesNotChangeStatus() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(false);

        var testedLotId = lot.getId();
        assertThrows(DonorNotVerifiedException.class, () -> service.publish(testedLotId));

        verify(lotRepository, never()).save(any());
        verifyNoInteractions(statusChanger, moderationPolicy);
    }

    @Test
    void publish_lotOfAnotherOrganization_throwsForbiddenBeforeAnyChange() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("чужий лот")).when(lotAccess).requireOwner(lot);

        var testedLotId = lot.getId();
        assertThrows(ForbiddenActionException.class, () -> service.publish(testedLotId));

        verifyNoInteractions(statusChanger, moderationPolicy, organizationAccess);
        verify(lotRepository, never()).save(any());
    }

    @Test
    void publish_invalidTransition_doesNotSave() {
        FoodLot lot = lot(LotStatus.PUBLISHED);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        given(moderationPolicy.requiresModeration(DONOR)).willReturn(false);
        doThrow(new InvalidLotStateException("перехід заборонено"))
                .when(statusChanger).transition(lot, LotStatus.PUBLISHED, "Публікація лоту");

        var testedLotId = lot.getId();
        assertThrows(InvalidLotStateException.class, () -> service.publish(testedLotId));

        assertNull(lot.getPublishedAt());
        verify(lotRepository, never()).save(any());
    }

    @Test
    void publish_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findByIdWithItems(id)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class, () -> service.publish(id));

        verify(lotRepository).findByIdWithItems(id);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void cancel_allowedState_transitionsAndSaves() {
        FoodLot lot = lot(LotStatus.PUBLISHED);
        givenLotWithItems(lot);

        LotResponse cancelled = service.cancel(lot.getId(), null);

        assertEquals(lot.getId(), cancelled.id());
        verify(statusChanger).transition(lot, LotStatus.CANCELLED, "Скасовано донором");
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void cancel_lotOfAnotherOrganization_throwsForbiddenAndDoesNotChangeStatus() {
        FoodLot lot = lot(LotStatus.PUBLISHED);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new ForbiddenActionException("чужий лот")).when(lotAccess).requireOwner(lot);

        var testedLotId = lot.getId();
        assertThrows(ForbiddenActionException.class, () -> service.cancel(testedLotId, null));

        verifyNoInteractions(statusChanger);
        verify(lotRepository, never()).save(any());
    }

    @Test
    void cancel_pickedUpLot_invalidTransition_doesNotSave() {
        FoodLot lot = lot(LotStatus.PICKED_UP);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        doThrow(new InvalidLotStateException("перехід заборонено"))
                .when(statusChanger).transition(lot, LotStatus.CANCELLED, "Скасовано донором");

        var testedLotId = lot.getId();
        assertThrows(InvalidLotStateException.class, () -> service.cancel(testedLotId, null));

        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository, never()).save(any());
        verify(statusChanger).transition(lot, LotStatus.CANCELLED, "Скасовано донором");
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void cancel_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findByIdWithItems(id)).willReturn(Optional.empty());

        assertThrows(LotNotFoundException.class, () -> service.cancel(id, null));

        verify(lotRepository).findByIdWithItems(id);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }

    @Test
    void approve_approved_publishesWithPublishedAt() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        givenLotWithItems(lot);
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);

        LotResponse result = service.approve(lot.getId(), new ApprovalRequest(true, "Все добре"));

        assertEquals(NOW, result.publishedAt());
        verify(statusChanger).transition(lot, LotStatus.PUBLISHED, "Все добре");
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void approve_rejected_returnsToDraftWithoutPublishedAt() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        givenLotWithItems(lot);

        LotResponse result = service.approve(lot.getId(), new ApprovalRequest(false, "Немає фото"));

        assertNull(result.publishedAt());
        verify(statusChanger).transition(lot, LotStatus.DRAFT, "Немає фото");
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void approve_withoutComment_usesDefaultComment() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        givenLotWithItems(lot);
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);

        service.approve(lot.getId(), new ApprovalRequest(true, null));

        verify(statusChanger).transition(lot, LotStatus.PUBLISHED, "Рішення модератора");
        verify(lotRepository).findByIdWithItems(lot.getId());
        verify(lotRepository).save(lot);
        verifyNoMoreInteractions(lotRepository, statusChanger);
    }

    @Test
    void approve_lotNotWaitingForModeration_throwsAndDoesNotTransition() {
        FoodLot lot = lot(LotStatus.CANCELLED);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));

        var testedLotId = lot.getId();
        var testedRequest = new ApprovalRequest(true, "Ок");
        assertThrows(InvalidLotStateException.class,
                () -> service.approve(testedLotId, testedRequest));

        verifyNoInteractions(statusChanger);
        verify(lotRepository, never()).save(any());
    }

    @Test
    void approve_draftLotCannotBePublishedByTheModerator() {
        FoodLot lot = lot(LotStatus.DRAFT);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));

        var testedLotId = lot.getId();
        var testedRequest = new ApprovalRequest(true, "Ок");
        assertThrows(InvalidLotStateException.class,
                () -> service.approve(testedLotId, testedRequest));

        verifyNoInteractions(statusChanger);
    }

    @Test
    void approve_approvedForNotVerifiedDonor_throwsAndKeepsModeration() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(false);

        var testedLotId = lot.getId();
        var testedRequest = new ApprovalRequest(true, "Ок");
        assertThrows(DonorNotVerifiedException.class,
                () -> service.approve(testedLotId, testedRequest));

        verifyNoInteractions(statusChanger);
    }

    @Test
    void approve_rejectedForNotVerifiedDonor_stillReturnsToDraft() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        givenLotWithItems(lot);

        service.approve(lot.getId(), new ApprovalRequest(false, "Немає верифікації"));

        verify(statusChanger).transition(lot, LotStatus.DRAFT, "Немає верифікації");
        verifyNoInteractions(organizationAccess);
    }

    @Test
    void approve_unknownLot_throwsLotNotFound() {
        UUID id = UUID.randomUUID();
        given(lotRepository.findByIdWithItems(id)).willReturn(Optional.empty());

        var testedRequest = new ApprovalRequest(true, null);
        assertThrows(LotNotFoundException.class, () -> service.approve(id, testedRequest));

        verify(lotRepository).findByIdWithItems(id);
        verifyNoMoreInteractions(lotRepository);
        verifyNoInteractions(statusChanger);
    }
    @Test
    void publish_emptyDraftIsRejected() {
        FoodLot lot = lot(LotStatus.DRAFT);
        lot.replaceItems(List.of());
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        UUID testedLotId = lot.getId();
        assertThrows(BusinessRuleException.class, () -> service.publish(testedLotId));
        verifyNoInteractions(statusChanger);
    }

    @Test
    void approve_expiredPickupWindowIsRejected() {
        FoodLot lot = lot(LotStatus.PENDING_MODERATION);
        lot.setPickupTo(NOW);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        UUID testedLotId = lot.getId();
        var testedRequest = new ApprovalRequest(true, null);
        assertThrows(InvalidPickupWindowException.class,
                () -> service.approve(testedLotId, testedRequest));
        verifyNoInteractions(statusChanger);
    }

    @Test
    void publish_itemDateBeforePickupEndIsRejected() {
        FoodLot lot = lot(LotStatus.DRAFT);
        lot.getItems().getFirst().setBestBefore(java.time.LocalDate.of(2026, 9, 20));
        lot.setPickupTo(NOW.plus(1, ChronoUnit.DAYS));
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        given(organizationAccess.isVerifiedDonor(DONOR)).willReturn(true);
        UUID testedLotId = lot.getId();
        assertThrows(BusinessRuleException.class, () -> service.publish(testedLotId));
        verifyNoInteractions(statusChanger);
    }

    @Test
    void cancel_reservedLotClearsReservationAfterRecordingTransition() {
        FoodLot lot = lot(LotStatus.RESERVED);
        UUID volunteerId = UUID.randomUUID();
        lot.setReservedByVolunteerId(volunteerId);
        lot.setReservedUntil(NOW.plusSeconds(1800));
        lot.setPickupTargetAt(NOW.plusSeconds(900));
        givenLotWithItems(lot);
        doAnswer(invocation -> {
            assertEquals(volunteerId, lot.getReservedByVolunteerId());
            lot.setStatus(LotStatus.CANCELLED);
            return null;
        }).when(statusChanger).transition(lot, LotStatus.CANCELLED, "Скасовано донором: Продукти пошкоджено");
        LotResponse response = service.cancel(lot.getId(), "Продукти пошкоджено");
        assertEquals(LotStatus.CANCELLED, response.status());
        assertNull(response.reservedByVolunteerId());
        assertNull(response.reservedUntil());
        assertNull(response.pickupTargetAt());
    }

    @Test
    void cancel_reservedLotRequiresReason() {
        FoodLot lot = lot(LotStatus.RESERVED);
        given(lotRepository.findByIdWithItems(lot.getId())).willReturn(Optional.of(lot));
        UUID testedLotId = lot.getId();
        assertThrows(BusinessRuleException.class, () -> service.cancel(testedLotId, " "));
        verifyNoInteractions(statusChanger);
    }

}

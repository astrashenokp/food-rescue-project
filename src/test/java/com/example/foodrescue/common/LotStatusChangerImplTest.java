package com.example.foodrescue.common;

import com.example.foodrescue.common.internal.LotStatusChangerImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class LotStatusChangerImplTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    @Mock
    private StatusHistoryRecorder statusHistoryRecorder;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private CurrentUser currentUser;

    private LotStatusChangerImpl statusChanger;

    @BeforeEach
    void setUp() {
        statusChanger = new LotStatusChangerImpl(
                statusHistoryRecorder, eventPublisher, currentUser, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private FoodLot createLot(LotStatus status) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setStatus(status);
        return lot;
    }

    @Test
    void transition_validTransition_updatesStatusAndRecordsHistory() {
        FoodLot lot = createLot(LotStatus.DRAFT);
        String comment = "Опубліковано";

        statusChanger.transition(lot, LotStatus.PUBLISHED, comment);

        assertEquals(LotStatus.PUBLISHED, lot.getStatus());
        verify(statusHistoryRecorder).recordTransition(lot.getId(), LotStatus.DRAFT, LotStatus.PUBLISHED, comment);
        verifyNoMoreInteractions(statusHistoryRecorder);
    }

    @Test
    void transition_publishedToReserved_updatesStatusAndRecordsHistory() {
        FoodLot lot = createLot(LotStatus.PUBLISHED);
        String comment = "Зарезервовано";

        statusChanger.transition(lot, LotStatus.RESERVED, comment);

        assertEquals(LotStatus.RESERVED, lot.getStatus());
        verify(statusHistoryRecorder).recordTransition(lot.getId(), LotStatus.PUBLISHED, LotStatus.RESERVED, comment);
        verifyNoMoreInteractions(statusHistoryRecorder);
    }

    @Test
    void transition_invalidTransition_throwsInvalidLotStateExceptionAndDoesNotChangeStatus() {
        FoodLot lot = createLot(LotStatus.DRAFT);

        assertThrows(InvalidLotStateException.class,
                () -> statusChanger.transition(lot, LotStatus.DELIVERED, "Невалідний перехід"));

        assertEquals(LotStatus.DRAFT, lot.getStatus());
        verifyNoInteractions(statusHistoryRecorder);
    }

    @Test
    void transition_fromTerminalState_throwsInvalidLotStateException() {
        FoodLot lot = createLot(LotStatus.CONFIRMED);

        assertThrows(InvalidLotStateException.class,
                () -> statusChanger.transition(lot, LotStatus.DRAFT, "Спроба змінити фінальний статус"));

        assertEquals(LotStatus.CONFIRMED, lot.getStatus());
        verifyNoInteractions(statusHistoryRecorder);
    }

    @Test
    void transition_validTransition_publishesEventWithAuthorDonorAndTime() {
        UUID author = UUID.randomUUID();
        UUID donor = UUID.randomUUID();
        FoodLot lot = createLot(LotStatus.DRAFT);
        lot.setDonorOrgId(donor);
        given(currentUser.userId()).willReturn(author);

        statusChanger.transition(lot, LotStatus.PUBLISHED, "Опубліковано");

        ArgumentCaptor<LotStatusChangedEvent> captor = ArgumentCaptor.forClass(LotStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        LotStatusChangedEvent event = captor.getValue();
        assertNotNull(event.eventId());
        assertEquals(lot.getId(), event.lotId());
        assertEquals(donor, event.donorOrgId());
        assertEquals(LotStatus.DRAFT, event.fromStatus());
        assertEquals(LotStatus.PUBLISHED, event.toStatus());
        assertEquals(author, event.changedByUserId());
        assertEquals(NOW, event.changedAt());
        assertNull(event.volunteerId());
    }

    @Test
    void transition_withoutAuthenticatedUser_publishesEventWithoutAuthor() {
        FoodLot lot = createLot(LotStatus.PUBLISHED);

        statusChanger.transition(lot, LotStatus.EXPIRED, "Вікно самовивозу минуло");

        ArgumentCaptor<LotStatusChangedEvent> captor = ArgumentCaptor.forClass(LotStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertNull(captor.getValue().changedByUserId());
    }

    @Test
    void transition_reservedToPublished_keepsVolunteerInEvent() {
        UUID volunteer = UUID.randomUUID();
        FoodLot lot = createLot(LotStatus.RESERVED);
        lot.setReservedByVolunteerId(volunteer);

        statusChanger.transition(lot, LotStatus.PUBLISHED, "Резерв знято");

        ArgumentCaptor<LotStatusChangedEvent> captor = ArgumentCaptor.forClass(LotStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(volunteer, captor.getValue().volunteerId());
    }

    @Test
    void transition_invalidTransition_publishesNothing() {
        FoodLot lot = createLot(LotStatus.CONFIRMED);

        assertThrows(InvalidLotStateException.class,
                () -> statusChanger.transition(lot, LotStatus.DRAFT, "Заборонено"));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void recordCreation_recordsHistoryWithoutFromStatusAndPublishesEvent() {
        FoodLot lot = createLot(LotStatus.DRAFT);

        statusChanger.recordCreation(lot, "Лот створено");

        verify(statusHistoryRecorder).recordTransition(lot.getId(), null, LotStatus.DRAFT, "Лот створено");
        ArgumentCaptor<LotStatusChangedEvent> captor = ArgumentCaptor.forClass(LotStatusChangedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertNull(captor.getValue().fromStatus());
        assertEquals(LotStatus.DRAFT, captor.getValue().toStatus());
    }
}

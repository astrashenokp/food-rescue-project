package com.example.foodrescue.common;

import com.example.foodrescue.common.internal.LotStatusHistoryRepository;
import com.example.foodrescue.common.internal.StatusHistoryRecorderImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class StatusHistoryRecorderImplTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-09-20T10:00:00Z");

    @Mock
    private LotStatusHistoryRepository historyRepository;

    @Mock
    private CurrentUser currentUser;

    private StatusHistoryRecorderImpl recorder;

    @BeforeEach
    void setUp() {
        recorder = new StatusHistoryRecorderImpl(
                historyRepository, Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC), currentUser);
    }

    @Test
    void record_savesHistoryEntryWithTimeFromClock() {
        UUID lotId = UUID.randomUUID();

        recorder.recordTransition(lotId, LotStatus.DRAFT, LotStatus.PUBLISHED, "Опубліковано");

        ArgumentCaptor<LotStatusHistory> captor = ArgumentCaptor.forClass(LotStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        verifyNoMoreInteractions(historyRepository);
        LotStatusHistory entry = captor.getValue();
        assertEquals(lotId, entry.getLotId());
        assertEquals(LotStatus.DRAFT, entry.getFromStatus());
        assertEquals(LotStatus.PUBLISHED, entry.getToStatus());
        assertEquals(FIXED_INSTANT, entry.getChangedAt());
        assertEquals("Опубліковано", entry.getComment());
    }

    @Test
    void record_savesAuthorOfCurrentUser() {
        UUID author = UUID.randomUUID();
        given(currentUser.userId()).willReturn(author);

        recorder.recordTransition(UUID.randomUUID(), LotStatus.DRAFT, LotStatus.PUBLISHED, "Опубліковано");

        ArgumentCaptor<LotStatusHistory> captor = ArgumentCaptor.forClass(LotStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertEquals(author, captor.getValue().getChangedByUserId());
    }

    @Test
    void record_withoutAuthenticatedUser_savesNullAuthor() {
        recorder.recordTransition(UUID.randomUUID(), LotStatus.PUBLISHED, LotStatus.EXPIRED, "Вікно минуло");

        ArgumentCaptor<LotStatusHistory> captor = ArgumentCaptor.forClass(LotStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertNull(captor.getValue().getChangedByUserId());
    }

    @Test
    void findByLot_returnsRepositoryResultInStoredOrder() {
        UUID lotId = UUID.randomUUID();
        List<LotStatusHistory> stored = List.of(
                new LotStatusHistory(lotId, LotStatus.DRAFT, LotStatus.PUBLISHED, FIXED_INSTANT, "Публікація"),
                new LotStatusHistory(lotId, LotStatus.PUBLISHED, LotStatus.RESERVED, FIXED_INSTANT, "Резерв"));
        UUID author = UUID.randomUUID();
        stored.getFirst().setChangedByUserId(author);
        given(historyRepository.findByLotIdOrderByIdAsc(lotId)).willReturn(stored);

        List<LotStatusHistoryEntry> result = recorder.findByLot(lotId);

        assertEquals(List.of(
                        new LotStatusHistoryEntry(null, LotStatus.DRAFT, LotStatus.PUBLISHED, FIXED_INSTANT, author, "Публікація"),
                        new LotStatusHistoryEntry(null, LotStatus.PUBLISHED, LotStatus.RESERVED, FIXED_INSTANT, null, "Резерв")),
                result);
        verify(historyRepository).findByLotIdOrderByIdAsc(lotId);
        verifyNoMoreInteractions(historyRepository);
    }

    @Test
    void findByLot_noEntries_returnsEmptyList() {
        UUID lotId = UUID.randomUUID();
        given(historyRepository.findByLotIdOrderByIdAsc(lotId)).willReturn(List.of());

        List<LotStatusHistoryEntry> result = recorder.findByLot(lotId);

        assertTrue(result.isEmpty());
        verify(historyRepository).findByLotIdOrderByIdAsc(lotId);
        verifyNoMoreInteractions(historyRepository);
    }
}

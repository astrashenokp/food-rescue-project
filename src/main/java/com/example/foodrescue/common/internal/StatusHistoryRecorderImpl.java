package com.example.foodrescue.common.internal;

import com.example.foodrescue.common.*;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class StatusHistoryRecorderImpl implements StatusHistoryRecorder {

    private final LotStatusHistoryRepository historyRepository;
    private final Clock clock;
    private final CurrentUser currentUser;

    public StatusHistoryRecorderImpl(LotStatusHistoryRepository historyRepository, Clock clock, CurrentUser currentUser) {
        this.historyRepository = historyRepository;
        this.clock = clock;
        this.currentUser = currentUser;
    }

    @Override
    public void recordTransition(UUID lotId, LotStatus from, LotStatus to, String comment) {
        LotStatusHistory entry = new LotStatusHistory(lotId, from, to, Instant.now(clock), comment);
        entry.setChangedByUserId(currentUser.userId());
        historyRepository.save(entry);
    }

    @Override
    public List<LotStatusHistoryEntry> findByLot(UUID lotId) {
        return historyRepository.findByLotIdOrderByIdAsc(lotId).stream()
                .map(entry -> new LotStatusHistoryEntry(entry.getId(), entry.getFromStatus(), entry.getToStatus(),
                        entry.getChangedAt(), entry.getChangedByUserId(), entry.getComment()))
                .toList();
    }
}

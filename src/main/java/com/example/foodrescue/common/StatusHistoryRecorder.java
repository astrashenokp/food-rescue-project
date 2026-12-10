package com.example.foodrescue.common;

import java.util.List;
import java.util.UUID;

public interface StatusHistoryRecorder {

    void recordTransition(UUID lotId, LotStatus from, LotStatus to, String comment);

    List<LotStatusHistoryEntry> findByLot(UUID lotId);
}

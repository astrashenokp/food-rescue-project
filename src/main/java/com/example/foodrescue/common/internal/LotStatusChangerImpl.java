package com.example.foodrescue.common.internal;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.InvalidLotStateException;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.LotStatusChangedEvent;
import com.example.foodrescue.common.LotStatusChanger;
import com.example.foodrescue.common.StatusHistoryRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class LotStatusChangerImpl implements LotStatusChanger {

    private final StatusHistoryRecorder statusHistoryRecorder;
    private final ApplicationEventPublisher eventPublisher;
    private final CurrentUser currentUser;
    private final Clock clock;

    public LotStatusChangerImpl(StatusHistoryRecorder statusHistoryRecorder,
                                ApplicationEventPublisher eventPublisher,
                                CurrentUser currentUser,
                                Clock clock) {
        this.statusHistoryRecorder = statusHistoryRecorder;
        this.eventPublisher = eventPublisher;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Override
    public void transition(FoodLot lot, LotStatus next, String comment) {
        LotStatus current = lot.getStatus();
        if (!current.canTransitionTo(next)) {
            throw new InvalidLotStateException(
                    "Лот " + lot.getId() + ": перехід " + current + " → " + next + " заборонено");
        }
        lot.setStatus(next);
        statusHistoryRecorder.recordTransition(lot.getId(), current, next, comment);
        publish(lot, current, next);
    }

    @Override
    public void recordCreation(FoodLot lot, String comment) {
        statusHistoryRecorder.recordTransition(lot.getId(), null, lot.getStatus(), comment);
        publish(lot, null, lot.getStatus());
    }

    private void publish(FoodLot lot, LotStatus from, LotStatus to) {
        eventPublisher.publishEvent(new LotStatusChangedEvent(
                UUID.randomUUID(), lot.getId(), lot.getDonorOrgId(), lot.getReservedByVolunteerId(),
                from, to, currentUser.userId(), Instant.now(clock)));
    }
}

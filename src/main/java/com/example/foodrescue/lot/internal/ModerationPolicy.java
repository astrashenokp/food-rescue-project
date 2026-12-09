package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ModerationPolicy {

    static final int MIN_DONOR_LOTS_FOR_MODERATION_CHECK = 5;
    static final int CANCELLATION_THRESHOLD_PERCENT = 20;

    private final LotRepository lotRepository;

    public ModerationPolicy(LotRepository lotRepository) {
        this.lotRepository = lotRepository;
    }

    public boolean requiresModeration(UUID donorOrgId) {
        return cancellationShareExceeded(donorOrgId);
    }

    private boolean cancellationShareExceeded(UUID donorOrgId) {
        long totalLots = lotRepository.countByDonorOrgId(donorOrgId);
        if (totalLots < MIN_DONOR_LOTS_FOR_MODERATION_CHECK) {
            return false;
        }
        long cancelledLots = lotRepository.countByDonorOrgIdAndStatus(donorOrgId, LotStatus.CANCELLED);
        return cancelledLots * 100 > totalLots * CANCELLATION_THRESHOLD_PERCENT;
    }
}

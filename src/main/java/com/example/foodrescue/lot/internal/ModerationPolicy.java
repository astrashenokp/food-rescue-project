package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.ComplaintStatus;
import com.example.foodrescue.lot.internal.complaint.QualityComplaintRepository;
import com.example.foodrescue.lot.internal.projection.WeightAccuracy;
import com.example.foodrescue.lot.internal.projection.WeightAccuracyRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class ModerationPolicy {

    static final int MIN_DONOR_LOTS_FOR_MODERATION_CHECK = 5;
    static final int CANCELLATION_THRESHOLD_PERCENT = 20;
    static final int CONFIRMED_COMPLAINTS_THRESHOLD = 2;
    static final Duration COMPLAINT_WINDOW = Duration.ofDays(30);
    static final int WEIGHT_DEVIATION_THRESHOLD_PERCENT = 20;
    static final int WEIGHT_HANDOVERS_CHECKED = 3;

    private final LotRepository lotRepository;
    private final QualityComplaintRepository complaintRepository;
    private final WeightAccuracyRepository weightAccuracyRepository;
    private final Clock clock;

    public ModerationPolicy(LotRepository lotRepository,
                            QualityComplaintRepository complaintRepository,
                            WeightAccuracyRepository weightAccuracyRepository,
                            Clock clock) {
        this.lotRepository = lotRepository;
        this.complaintRepository = complaintRepository;
        this.weightAccuracyRepository = weightAccuracyRepository;
        this.clock = clock;
    }

    public boolean requiresModeration(UUID donorOrgId) {
        long totalLots = lotRepository.countByDonorOrgId(donorOrgId);
        long cancelledLots = totalLots < MIN_DONOR_LOTS_FOR_MODERATION_CHECK ? 0
                : lotRepository.countByDonorOrgIdAndStatus(donorOrgId, LotStatus.CANCELLED);
        return requiresModeration(donorOrgId, totalLots, cancelledLots);
    }

    public boolean requiresModeration(UUID donorOrgId, long totalLots, long cancelledLots) {
        return cancellationShareExceeded(totalLots, cancelledLots)
                || confirmedComplaintsExceeded(donorOrgId)
                || weightDeviationExceeded(donorOrgId);
    }

    private boolean cancellationShareExceeded(long totalLots, long cancelledLots) {
        return totalLots >= MIN_DONOR_LOTS_FOR_MODERATION_CHECK
                && cancelledLots * 100 > totalLots * CANCELLATION_THRESHOLD_PERCENT;
    }

    private boolean confirmedComplaintsExceeded(UUID donorOrgId) {
        Instant since = Instant.now(clock).minus(COMPLAINT_WINDOW);
        return complaintRepository.countByDonorOrgIdAndStatusAndReviewedAtAfter(
                donorOrgId, ComplaintStatus.CONFIRMED, since) >= CONFIRMED_COMPLAINTS_THRESHOLD;
    }

    private boolean weightDeviationExceeded(UUID donorOrgId) {
        List<WeightAccuracy> lastHandovers = weightAccuracyRepository.findTop3ByDonorOrgIdOrderByRecordedAtDesc(donorOrgId);
        if (lastHandovers.size() < WEIGHT_HANDOVERS_CHECKED) {
            return false;
        }
        BigDecimal threshold = BigDecimal.valueOf(WEIGHT_DEVIATION_THRESHOLD_PERCENT);
        return lastHandovers.stream().allMatch(handover -> handover.getDeviationPercent().compareTo(threshold) > 0);
    }
}

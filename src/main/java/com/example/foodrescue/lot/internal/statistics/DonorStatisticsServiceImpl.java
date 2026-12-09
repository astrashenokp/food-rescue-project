package com.example.foodrescue.lot.internal.statistics;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.StatusHistoryRecorder;
import com.example.foodrescue.lot.ComplaintStatus;
import com.example.foodrescue.lot.DonorStatistics;
import com.example.foodrescue.lot.DonorStatisticsService;
import com.example.foodrescue.lot.internal.ModerationPolicy;
import com.example.foodrescue.lot.internal.complaint.QualityComplaintRepository;
import com.example.foodrescue.lot.internal.projection.WeightAccuracyRepository;
import com.example.foodrescue.lot.internal.stats.DonorStats;
import com.example.foodrescue.lot.internal.stats.DonorStatsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
public class DonorStatisticsServiceImpl implements DonorStatisticsService {

    private final LotRepository lotRepository;
    private final StatusHistoryRecorder historyRecorder;
    private final DonorStatsRepository donorStatsRepository;
    private final QualityComplaintRepository complaintRepository;
    private final WeightAccuracyRepository weightAccuracyRepository;
    private final ModerationPolicy moderationPolicy;
    private final CurrentUser currentUser;

    public DonorStatisticsServiceImpl(LotRepository lotRepository,
                                      StatusHistoryRecorder historyRecorder,
                                      DonorStatsRepository donorStatsRepository,
                                      QualityComplaintRepository complaintRepository,
                                      WeightAccuracyRepository weightAccuracyRepository,
                                      ModerationPolicy moderationPolicy,
                                      CurrentUser currentUser) {
        this.lotRepository = lotRepository;
        this.historyRecorder = historyRecorder;
        this.donorStatsRepository = donorStatsRepository;
        this.complaintRepository = complaintRepository;
        this.weightAccuracyRepository = weightAccuracyRepository;
        this.moderationPolicy = moderationPolicy;
        this.currentUser = currentUser;
    }

    @Override
    @Transactional(readOnly = true)
    public DonorStatistics getOwn() {
        UUID profileId = currentUser.profileId();
        if (profileId == null) {
            throw new ForbiddenActionException("Профіль донора не визначено");
        }
        return compute(profileId);
    }

    @Override
    @Transactional(readOnly = true)
    public DonorStatistics getFor(UUID donorOrgId) {
        return compute(donorOrgId);
    }

    private DonorStatistics compute(UUID donorOrgId) {
        List<FoodLot> expired = lotRepository.findByDonorOrgIdAndStatus(donorOrgId, LotStatus.EXPIRED);
        long expiredAfterReservation = expired.stream().filter(this::wasReserved).count();
        DonorStats delivery = donorStatsRepository.findById(donorOrgId).orElse(null);
        return new DonorStatistics(
                donorOrgId,
                lotRepository.countByDonorOrgId(donorOrgId),
                lotRepository.countByDonorOrgIdAndStatus(donorOrgId, LotStatus.CANCELLED),
                expired.size(),
                expiredAfterReservation,
                delivery == null ? 0 : delivery.getConfirmedLots(),
                delivery == null ? 0 : delivery.getDisputedLots(),
                complaintRepository.countByDonorOrgId(donorOrgId),
                complaintRepository.countByDonorOrgIdAndStatus(donorOrgId, ComplaintStatus.CONFIRMED),
                weightAccuracyRepository.countByDonorOrgId(donorOrgId),
                averageDeviation(donorOrgId),
                moderationPolicy.requiresModeration(donorOrgId));
    }

    private boolean wasReserved(FoodLot lot) {
        return historyRecorder.findByLot(lot.getId()).stream()
                .anyMatch(entry -> entry.getFromStatus() == LotStatus.RESERVED);
    }

    private BigDecimal averageDeviation(UUID donorOrgId) {
        BigDecimal average = weightAccuracyRepository.averageDeviation(donorOrgId);
        return average == null ? BigDecimal.ZERO.setScale(2) : average.setScale(2, RoundingMode.HALF_UP);
    }
}

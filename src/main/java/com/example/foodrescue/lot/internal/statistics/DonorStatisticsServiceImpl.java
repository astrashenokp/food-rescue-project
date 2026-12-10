package com.example.foodrescue.lot.internal.statistics;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.lot.DonorStatistics;
import com.example.foodrescue.lot.DonorStatisticsService;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class DonorStatisticsServiceImpl implements DonorStatisticsService {

    private final DonorStatisticsCalculator calculator;
    private final CurrentUser currentUser;

    public DonorStatisticsServiceImpl(DonorStatisticsCalculator calculator, CurrentUser currentUser) {
        this.calculator = calculator;
        this.currentUser = currentUser;
    }

    @Override
    public DonorStatistics getOwn() {
        UUID profileId = currentUser.profileId();
        if (profileId == null) {
            throw new ForbiddenActionException("Профіль донора не визначено");
        }
        return calculator.compute(profileId);
    }

    @Override
    public DonorStatistics getFor(UUID donorOrgId) {
        return calculator.compute(donorOrgId);
    }
}

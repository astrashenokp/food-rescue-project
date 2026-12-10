package com.example.foodrescue.volunteer.internal.strategy;

import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.volunteer.VolunteerTier;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class StandardAccess implements ReservationAccessStrategy {

    @Override
    public VolunteerTier tier() {
        return VolunteerTier.STANDARD;
    }

    @Override
    public boolean canReserve(FoodLot lot, Instant now) {
        return !ReservationPriority.isReservedForTrusted(lot, now);
    }
}

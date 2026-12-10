package com.example.foodrescue.volunteer.internal.strategy;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.FoodLot;
import com.example.foodrescue.volunteer.VolunteerTier;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class RestrictedAccess implements ReservationAccessStrategy {

    @Override
    public VolunteerTier tier() {
        return VolunteerTier.RESTRICTED;
    }

    @Override
    public boolean canReserve(FoodLot lot, Instant now) {
        FoodCategory category = lot.getCategory();
        if (category != FoodCategory.BAKERY && category != FoodCategory.GROCERY) {
            return false;
        }
        return !ReservationPriority.isReservedForTrusted(lot, now);
    }
}

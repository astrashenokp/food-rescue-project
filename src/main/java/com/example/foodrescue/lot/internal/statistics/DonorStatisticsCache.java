package com.example.foodrescue.lot.internal.statistics;

import com.example.foodrescue.common.LotStatusChangedEvent;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DonorStatisticsCache {

    public static final String NAME = "donorStatistics";

    @TransactionalEventListener(fallbackExecution = true)
    @CacheEvict(cacheNames = NAME, key = "#event.donorOrgId()")
    void onLotStatusChanged(LotStatusChangedEvent event) {
        // Cache eviction is performed by the @CacheEvict interceptor after the event.
    }
}

package com.example.foodrescue.lot;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.LotStatusChangedEvent;
import com.example.foodrescue.lot.internal.statistics.DonorStatisticsCache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@WithMockUser(roles = "ADMIN")
class DonorStatisticsCacheIntegrationTest {

    @Autowired
    DonorStatisticsService statisticsService;

    @Autowired
    LotRepository lotRepository;

    @Autowired
    CacheManager cacheManager;

    @Autowired
    ApplicationEventPublisher publisher;

    @Autowired
    JdbcClient jdbc;

    private final UUID donor = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        TestOrganizations.put(jdbc, donor, "DONOR", true);
        cache().clear();
    }

    @Test
    void getFor_SecondCallIsServedFromCacheUntilTheDonorLotsChange() {
        lotRepository.save(LotTestData.lot(donor, LotStatus.DRAFT, Instant.now(), 1));
        assertThat(statisticsService.getFor(donor).totalLots()).isEqualTo(1);
        assertThat(cache().get(donor)).isNotNull();

        lotRepository.save(LotTestData.lot(donor, LotStatus.DRAFT, Instant.now(), 1));

        assertThat(statisticsService.getFor(donor).totalLots()).isEqualTo(1);
    }

    @Test
    void statusChangeEvent_EvictsOnlyThatDonorEntry() {
        UUID otherDonor = UUID.randomUUID();
        TestOrganizations.put(jdbc, otherDonor, "DONOR", true);
        lotRepository.save(LotTestData.lot(donor, LotStatus.DRAFT, Instant.now(), 1));
        statisticsService.getFor(donor);
        statisticsService.getFor(otherDonor);
        lotRepository.save(LotTestData.lot(donor, LotStatus.DRAFT, Instant.now(), 1));

        publisher.publishEvent(new LotStatusChangedEvent(UUID.randomUUID(), UUID.randomUUID(), donor, null,
                LotStatus.DRAFT, LotStatus.PUBLISHED, null, Instant.now()));

        assertThat(cache().get(donor)).isNull();
        assertThat(cache().get(otherDonor)).isNotNull();
        assertThat(statisticsService.getFor(donor).totalLots()).isEqualTo(2);
    }

    private Cache cache() {
        return cacheManager.getCache(DonorStatisticsCache.NAME);
    }
}

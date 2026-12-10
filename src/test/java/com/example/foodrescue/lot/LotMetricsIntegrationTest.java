package com.example.foodrescue.lot;

import com.example.foodrescue.AsDonorA;
import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.TestProfiles;
import com.example.foodrescue.AuditTestSupport;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class LotMetricsIntegrationTest {

    @Autowired
    LotService lotService;

    @Autowired
    MeterRegistry registry;

    @Autowired
    JdbcClient jdbc;

    @Test
    @AsDonorA
    void publishing_IncrementsStatusChangeCounterAfterCommit() {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", true);
        double before = count("PUBLISHED");

        var lot = lotService.create(AuditTestSupport.lotRequest("Метрика"));
        lotService.publish(lot.id());

        assertThat(count("PUBLISHED")).isEqualTo(before + 1);
    }

    private double count(String status) {
        var counter = registry.find("foodrescue.lot.status.changes").tag("to", status).counter();
        return counter == null ? 0 : counter.count();
    }
}

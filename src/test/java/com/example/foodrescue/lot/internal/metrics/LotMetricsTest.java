package com.example.foodrescue.lot.internal.metrics;

import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.LotStatusChangedEvent;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LotMetricsTest {

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final LotMetrics metrics = new LotMetrics(registry);

    @Test
    void on_CountsChangesSeparatelyPerTargetStatus() {
        metrics.on(event(LotStatus.PUBLISHED));
        metrics.on(event(LotStatus.PUBLISHED));
        metrics.on(event(LotStatus.CANCELLED));

        assertThat(registry.get(LotMetrics.STATUS_CHANGES).tag("to", "PUBLISHED").counter().count()).isEqualTo(2.0);
        assertThat(registry.get(LotMetrics.STATUS_CHANGES).tag("to", "CANCELLED").counter().count()).isEqualTo(1.0);
    }

    @Test
    void on_CreationWithoutPreviousStatus_IsCountedAsDraft() {
        metrics.on(new LotStatusChangedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                null, LotStatus.DRAFT, null, Instant.now()));

        assertThat(registry.get(LotMetrics.STATUS_CHANGES).tag("to", "DRAFT").counter().count()).isEqualTo(1.0);
    }

    private LotStatusChangedEvent event(LotStatus to) {
        return new LotStatusChangedEvent(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                LotStatus.DRAFT, to, UUID.randomUUID(), Instant.now());
    }
}

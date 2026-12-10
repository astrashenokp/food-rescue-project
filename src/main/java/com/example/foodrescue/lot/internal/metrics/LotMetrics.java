package com.example.foodrescue.lot.internal.metrics;

import com.example.foodrescue.common.LotStatusChangedEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class LotMetrics {

    static final String STATUS_CHANGES = "foodrescue.lot.status.changes";

    private final MeterRegistry registry;

    public LotMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    @TransactionalEventListener
    void on(LotStatusChangedEvent event) {
        Counter.builder(STATUS_CHANGES)
                .description("Кількість змін статусу лотів за цільовим статусом")
                .tag("to", event.toStatus().name())
                .register(registry)
                .increment();
    }
}

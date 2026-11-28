package com.example.foodrescue.delivery;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class FailStaleDeliveriesJob {

    private static final Logger log = LoggerFactory.getLogger(FailStaleDeliveriesJob.class);

    private final DeliveryService deliveryService;

    public FailStaleDeliveriesJob(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Scheduled(initialDelay = 10, fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    @SchedulerLock(name = "failStaleDeliveries", lockAtLeastFor = "25s", lockAtMostFor = "5m")
    public void run() {
        log.info("Позначено невдалих доставок: {}", deliveryService.failStaleDeliveries());
    }
}

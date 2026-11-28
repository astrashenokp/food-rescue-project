package com.example.foodrescue.delivery;

import com.example.foodrescue.delivery.internal.DeliveryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class DeliveryCountReporter {

    private static final Logger log = LoggerFactory.getLogger(DeliveryCountReporter.class);

    private final DeliveryRepository deliveryRepository;

    public DeliveryCountReporter(DeliveryRepository deliveryRepository) {
        this.deliveryRepository = deliveryRepository;
    }

    @Scheduled(initialDelay = 10, fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    public void run() {
        log.info("Кількість доставок: {}", deliveryRepository.count());
    }
}

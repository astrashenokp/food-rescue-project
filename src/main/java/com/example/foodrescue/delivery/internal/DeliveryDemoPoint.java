package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.delivery.DestinationPoint;
import com.example.foodrescue.delivery.DestinationPointRepository;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DeliveryDemoPoint implements CommandLineRunner {
    public static final UUID FUND = UUID.fromString("00000000-0000-0000-0000-00000000f001");
    public static final UUID POINT = UUID.fromString("00000000-0000-0000-0000-00000000f101");
    private final DestinationPointRepository repository;

    public DeliveryDemoPoint(DestinationPointRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        if (!repository.existsById(POINT)) {
            try {
                repository.saveAndFlush(
                        new DestinationPoint(
                                POINT,
                                FUND,
                                "Демонстраційний пункт фонду",
                                "Київ, вул. Благодійна, 1",
                                "08:00-20:00",
                                Set.of(FoodCategory.values())));
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                if (!repository.existsById(POINT)) throw ex;
            }
        }
    }
}

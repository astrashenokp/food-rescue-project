package com.example.foodrescue.lot.internal.projection;

import com.example.foodrescue.common.DeliveryMetricsEvent;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class DeliveryMetricsListener {

    private final DeliveryProjection projection;

    public DeliveryMetricsListener(DeliveryProjection projection) {
        this.projection = projection;
    }

    @ApplicationModuleListener
    void on(DeliveryMetricsEvent event) {
        projection.apply(event);
    }
}

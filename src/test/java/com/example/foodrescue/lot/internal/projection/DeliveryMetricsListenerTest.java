package com.example.foodrescue.lot.internal.projection;

import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

@ExtendWith(MockitoExtension.class)
class DeliveryMetricsListenerTest {

    @Mock
    DeliveryProjection projection;

    @Test
    void on_ShouldPassEventToProjection() {
        DeliveryMetricsEvent event = new DeliveryMetricsEvent(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), LotStatus.CONFIRMED, BigDecimal.TEN,
                BigDecimal.TEN, BigDecimal.TEN, Instant.now(), Instant.now(), Instant.now(), false);

        new DeliveryMetricsListener(projection).on(event);

        verify(projection).apply(event);
        verifyNoMoreInteractions(projection);
    }
}

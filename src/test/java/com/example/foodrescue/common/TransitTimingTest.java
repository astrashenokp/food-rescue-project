package com.example.foodrescue.common;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransitTimingTest {

    @Test
    void comparesTransitWithoutLosingSubsecondPrecision() {
        Instant pickup = Instant.parse("2026-01-01T00:00:00Z");
        Duration timeout = Duration.ofHours(6);
        Instant deadline = pickup.plus(timeout);

        assertFalse(TransitTiming.isLate(pickup, deadline.minusNanos(1), timeout));
        assertFalse(TransitTiming.isLate(pickup, deadline, timeout));
        assertTrue(TransitTiming.isLate(pickup, deadline.plusNanos(1), timeout));
    }
}

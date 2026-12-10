package com.example.foodrescue.common;

import java.time.Duration;
import java.time.Instant;

public final class TransitTiming {

    private TransitTiming() {
    }

    public static boolean isLate(Instant pickedUpAt, Instant deliveredAt, Duration timeout) {
        return Duration.between(pickedUpAt, deliveredAt).compareTo(timeout) > 0;
    }
}

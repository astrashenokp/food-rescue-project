package com.example.foodrescue.common;

public final class CoordinatesCheck {

    private CoordinatesCheck() {
    }

    public static void requirePair(Double latitude, Double longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw new BusinessRuleException("Координати задаються парою: широта і довгота разом");
        }
    }
}

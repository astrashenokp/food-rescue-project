package com.example.foodrescue.volunteer;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VolunteerSettings(
        @NotNull(message = "Тип транспорту обов'язковий") TransportType transportType,
        @NotBlank(message = "Зона активності обов'язкова")
        @Size(max = 100, message = "Зона активності максимум 100 символів") String activityZone,
        Double centerLatitude, Double centerLongitude, Double radiusKm) {

    @AssertTrue(message = "Вкажіть широту від −90 до 90, довготу від −180 до 180 та додатний радіус або залиште всі три поля порожніми")
    public boolean isSearchAreaValid() {
        if (centerLatitude == null && centerLongitude == null && radiusKm == null) {
            return true;
        }
        return within(centerLatitude, 90) && within(centerLongitude, 180)
                && radiusKm != null && Double.isFinite(radiusKm) && radiusKm > 0;
    }

    private static boolean within(Double value, int limit) {
        return value != null && Math.abs(value) <= limit;
    }
}

package com.example.foodrescue.organization;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OrganizationRequest(
        @NotBlank(message = "Назва обов'язкова")
        @Size(min = 2, max = 150, message = "Назва від 2 до 150 символів")
        @Schema(example = "Пекарня «Хлібна»") String name,

        @NotNull(message = "Тип організації обов'язковий")
        OrganizationType type,

        @NotBlank(message = "Податковий код обов'язковий")
        @Pattern(regexp = "^\\d{8}(\\d{2})?$", message = "Податковий код: 8 або 10 цифр")
        @Schema(example = "12345678") String taxId,

        @NotBlank(message = "Телефон обов'язковий")
        @Pattern(regexp = "^\\+380\\d{9}$", message = "Формат: +380XXXXXXXXX")
        String contactPhone,

        @NotBlank(message = "Місто обов'язкове")
        @Size(max = 100, message = "Місто до 100 символів")
        String city,

        @NotBlank(message = "Вулиця обов'язкова")
        @Size(max = 150, message = "Вулиця до 150 символів")
        String street,

        @NotBlank(message = "Будинок обов'язковий")
        @Size(max = 20, message = "Будинок до 20 символів")
        String building,

        @DecimalMin(value = "-90.0", message = "Широта від -90 до 90")
        @DecimalMax(value = "90.0", message = "Широта від -90 до 90")
        Double latitude,

        @DecimalMin(value = "-180.0", message = "Довгота від -180 до 180")
        @DecimalMax(value = "180.0", message = "Довгота від -180 до 180")
        Double longitude) {
}

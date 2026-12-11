package com.example.foodrescue.delivery;

import com.example.foodrescue.common.FoodCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

import java.util.Set;
import java.util.UUID;

public record DestinationPointRequest(
        @NotNull(message = "Організація обов'язкова")
        UUID organizationId,

        @NotBlank(message = "Назва обов'язкова")
        @Size(min = 2, max = 100, message = "Назва від 2 до 100 символів")
        @Schema(example = "Їдальня \"Тепла хата\"")
        String name,

        @NotBlank(message = "Адреса обов'язкова")
        @Size(max = 200, message = "Адреса максимум 200 символів")
        String address,

        @NotBlank(message = "Години роботи обов'язкові")
        @Pattern(regexp = DestinationPointRequest.WORKING_HOURS_PATTERN, message = "Вкажіть дійсний час у форматі HH:mm-HH:mm")
        String workingHours,

        @NotEmpty(message = "Потрібна хоча б одна категорія")
        Set<FoodCategory> acceptedCategories) {

        public static final String WORKING_HOURS_PATTERN = "^(?:[01][0-9]|2[0-3]):[0-5][0-9]-(?:[01][0-9]|2[0-3]):[0-5][0-9]$";
}

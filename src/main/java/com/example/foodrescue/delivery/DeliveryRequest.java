package com.example.foodrescue.delivery;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record DeliveryRequest(
        @NotNull(message = "Пункт призначення обов'язковий")
        @Schema(description = "Координатор призначає пункт; волонтер лише підтверджує раніше призначений ID")
        UUID destinationPointId) {
}

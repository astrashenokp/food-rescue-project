package com.example.foodrescue.lot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record QualityComplaintRequest(
        @NotNull UUID lotId,
        @NotBlank(message = "Опис скарги є обов’язковим")
        @Size(min = 5, max = 1000, message = "Опис скарги має містити від 5 до 1000 символів") String description) {

    public QualityComplaintRequest {
        description = description == null ? null : description.trim();
    }
}

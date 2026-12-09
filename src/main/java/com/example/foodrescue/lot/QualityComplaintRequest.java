package com.example.foodrescue.lot;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record QualityComplaintRequest(
        @NotNull UUID lotId,
        @NotBlank @Size(min = 5, max = 1000) String description) {
}

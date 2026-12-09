package com.example.foodrescue.organization;

import jakarta.validation.constraints.NotNull;

public record VerificationRequest(@NotNull Boolean verified) {
}

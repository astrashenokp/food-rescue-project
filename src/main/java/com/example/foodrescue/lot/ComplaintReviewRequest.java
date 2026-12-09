package com.example.foodrescue.lot;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ComplaintReviewRequest(
        @NotNull Boolean confirmed,
        @Size(max = 300) String comment) {
}

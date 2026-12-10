package com.example.foodrescue.lot;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ComplaintReviewRequest(
        @NotNull(message = "Оберіть рішення") Boolean confirmed,
        @Size(max = 300, message = "Коментар має містити до 300 символів") String comment) {
}

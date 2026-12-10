package com.example.foodrescue.lot;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApprovalRequest(
        @NotNull(message = "Оберіть рішення") Boolean approved,
        @Size(max = 300, message = "Коментар має містити до 300 символів") String comment) {
}

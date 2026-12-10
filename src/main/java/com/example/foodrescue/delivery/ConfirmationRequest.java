package com.example.foodrescue.delivery;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ConfirmationRequest(
        @NotBlank(message = "Код підтвердження обов'язковий")
        @Pattern(regexp = "^\\d{6}$", message = "Код має містити 6 цифр")
        String confirmationCode,
        @NotNull(message = "Отримана вага обов'язкова")
        @DecimalMin(value = "0.0", message = "Вага не може бути від'ємною")
        @Digits(integer = 8, fraction = 2, message = "Вага: до 8 цифр до коми та до 2 після коми")
        BigDecimal receivedWeightKg) {
    @Override
    public String toString() {
        return "Confirmation[code=[REDACTED]]";
    }
}

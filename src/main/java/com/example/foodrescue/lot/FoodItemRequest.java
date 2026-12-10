package com.example.foodrescue.lot;

import com.example.foodrescue.common.ItemUnit;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FoodItemRequest(
        @NotBlank(message = "Назва продукту є обов’язковою")
        @Size(max = 100, message = "Назва продукту має містити до 100 символів") String name,
        @NotNull(message = "Вкажіть кількість")
        @Positive(message = "Кількість має бути більшою за нуль")
        @Digits(integer = 8, fraction = 2, message = "Кількість: до 8 цифр цілої частини та 2 після коми")
        BigDecimal quantity,
        @NotNull(message = "Оберіть одиницю виміру") ItemUnit unit,
        @FutureOrPresent(message = "Термін придатності не може бути в минулому") LocalDate bestBefore) {

    public FoodItemRequest {
        name = name == null ? null : name.trim();
    }
}

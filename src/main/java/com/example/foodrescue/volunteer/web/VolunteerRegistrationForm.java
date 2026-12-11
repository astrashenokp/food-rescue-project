package com.example.foodrescue.volunteer.web;

import com.example.foodrescue.volunteer.TransportType;
import com.example.foodrescue.volunteer.VolunteerRequest;
import jakarta.validation.constraints.*;

public record VolunteerRegistrationForm(
        @NotBlank(message = "Вкажіть ім’я користувача")
        @Pattern(regexp = "[a-zA-Z0-9._-]{3,50}", message = "Логін: 3–50 латинських літер, цифр або символів . _ -")
        String username,
        @NotBlank(message = "Вкажіть пароль")
        @Size(min = 8, max = 128, message = "Пароль має містити від 8 до 128 символів")
        String password,
        @NotBlank(message = "Повторіть пароль")
        @Size(max = 128, message = "Пароль має містити до 128 символів")
        String passwordConfirmation,
        @NotBlank(message = "Вкажіть ім’я та прізвище")
        @Size(min = 2, max = 100, message = "Ім’я має містити від 2 до 100 символів")
        String fullName,
        @NotBlank(message = "Вкажіть email")
        @Email(message = "Невірний формат email")
        @Size(max = 254, message = "Email має містити до 254 символів")
        String email,
        @NotBlank(message = "Вкажіть телефон")
        @Pattern(regexp = "^\\+380\\d{9}$", message = "Формат: +380XXXXXXXXX")
        String phone,
        @NotNull(message = "Оберіть тип транспорту")
        TransportType transportType,
        @NotBlank(message = "Вкажіть зону активності")
        @Size(max = 100, message = "Зона активності має містити до 100 символів")
        String activityZone) {

    public VolunteerRequest toRequest() {
        return new VolunteerRequest(fullName, email, phone, transportType, activityZone);
    }

    @Override
    public String toString() {
        return "VolunteerRegistrationForm[redacted]";
    }
}

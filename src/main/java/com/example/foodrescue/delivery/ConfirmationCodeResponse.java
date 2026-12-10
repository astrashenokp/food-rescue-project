package com.example.foodrescue.delivery;

public record ConfirmationCodeResponse(String confirmationCode) {
    @Override
    public String toString() {
        return "ConfirmationCodeResponse[confirmationCode=[REDACTED]]";
    }
}

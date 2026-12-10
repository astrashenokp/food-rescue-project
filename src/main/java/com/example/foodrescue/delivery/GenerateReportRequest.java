package com.example.foodrescue.delivery;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record GenerateReportRequest(
        @NotBlank @Pattern(regexp = GenerateReportRequest.PERIOD_PATTERN) String period) {
    public static final String PERIOD_PATTERN = "\\d{4}-(0[1-9]|1[0-2])";
}

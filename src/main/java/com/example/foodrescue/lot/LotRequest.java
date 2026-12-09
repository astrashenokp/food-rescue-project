package com.example.foodrescue.lot;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.StorageCondition;
import com.example.foodrescue.lot.internal.validation.ValidPickupWindow;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@ValidPickupWindow
public record LotRequest(
        @NotNull UUID donorOrgId,
        @NotBlank @Size(min = 3, max = 100)
        @Schema(example = "Випічка з кінця дня") String title,
        @NotNull FoodCategory category,
        @NotEmpty List<@Valid FoodItemRequest> items,
        @NotNull @DecimalMin("0.1") BigDecimal totalWeightKg,
        @NotNull StorageCondition storageCondition,
        @NotBlank @Size(max = 200) String pickupAddress,
        @NotNull @Future Instant pickupFrom,
        @NotNull @Future Instant pickupTo,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double pickupLatitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double pickupLongitude) {

    public LotRequest(UUID donorOrgId, String title, FoodCategory category, List<FoodItemRequest> items,
                      BigDecimal totalWeightKg, StorageCondition storageCondition, String pickupAddress,
                      Instant pickupFrom, Instant pickupTo) {
        this(donorOrgId, title, category, items, totalWeightKg, storageCondition, pickupAddress,
                pickupFrom, pickupTo, null, null);
    }
}

package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.StorageCondition;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class LotForm {

    public static final int ITEM_ROWS = 4;

    @NotBlank(message = "Назва є обов’язковою")
    @Size(min = 3, max = 100, message = "Назва має містити від 3 до 100 символів")
    private String title = "";

    @NotNull(message = "Оберіть категорію")
    private FoodCategory category;

    private List<LotItemForm> items = emptyRows();

    @NotNull(message = "Вкажіть вагу")
    @DecimalMin(value = "0.1", message = "Вага має бути не менше 0.1")
    @Digits(integer = 8, fraction = 2, message = "Вага: до 8 цифр цілої частини та 2 після коми")
    private BigDecimal totalWeightKg;

    @NotNull(message = "Оберіть умови зберігання")
    private StorageCondition storageCondition;

    @NotBlank(message = "Адреса є обов’язковою")
    @Size(max = 200, message = "Адреса має містити до 200 символів")
    private String pickupAddress = "";

    @NotNull(message = "Позначте місце самовивозу на карті (широта)")
    @DecimalMin(value = "-90.0", message = "Широта від -90 до 90")
    @DecimalMax(value = "90.0", message = "Широта від -90 до 90")
    private Double pickupLatitude;

    @NotNull(message = "Позначте місце самовивозу на карті (довгота)")
    @DecimalMin(value = "-180.0", message = "Довгота від -180 до 180")
    @DecimalMax(value = "180.0", message = "Довгота від -180 до 180")
    private Double pickupLongitude;

    @NotNull(message = "Вкажіть початок вікна")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime pickupFrom;

    @NotNull(message = "Вкажіть кінець вікна")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime pickupTo;

    private static List<LotItemForm> emptyRows() {
        List<LotItemForm> rows = new ArrayList<>();
        for (int i = 0; i < ITEM_ROWS; i++) {
            rows.add(new LotItemForm());
        }
        return rows;
    }

    public void padItemRows() {
        while (items.size() < ITEM_ROWS) {
            items.add(new LotItemForm());
        }
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public FoodCategory getCategory() {
        return category;
    }

    public void setCategory(FoodCategory category) {
        this.category = category;
    }

    public List<LotItemForm> getItems() {
        return items;
    }

    public void setItems(List<LotItemForm> items) {
        this.items = items;
    }

    public BigDecimal getTotalWeightKg() {
        return totalWeightKg;
    }

    public void setTotalWeightKg(BigDecimal totalWeightKg) {
        this.totalWeightKg = totalWeightKg;
    }

    public StorageCondition getStorageCondition() {
        return storageCondition;
    }

    public void setStorageCondition(StorageCondition storageCondition) {
        this.storageCondition = storageCondition;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public void setPickupAddress(String pickupAddress) {
        this.pickupAddress = pickupAddress;
    }

    public Double getPickupLatitude() {
        return pickupLatitude;
    }

    public void setPickupLatitude(Double pickupLatitude) {
        this.pickupLatitude = pickupLatitude;
    }

    public Double getPickupLongitude() {
        return pickupLongitude;
    }

    public void setPickupLongitude(Double pickupLongitude) {
        this.pickupLongitude = pickupLongitude;
    }

    public LocalDateTime getPickupFrom() {
        return pickupFrom;
    }

    public void setPickupFrom(LocalDateTime pickupFrom) {
        this.pickupFrom = pickupFrom;
    }

    public LocalDateTime getPickupTo() {
        return pickupTo;
    }

    public void setPickupTo(LocalDateTime pickupTo) {
        this.pickupTo = pickupTo;
    }
}

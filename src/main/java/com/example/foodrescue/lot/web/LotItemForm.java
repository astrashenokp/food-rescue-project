package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.ItemUnit;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public class LotItemForm {

    private String name;
    private BigDecimal quantity;
    private ItemUnit unit;
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate bestBefore;

    public boolean isBlank() {
        return (name == null || name.isBlank()) && quantity == null && unit == null && bestBefore == null;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public ItemUnit getUnit() {
        return unit;
    }

    public void setUnit(ItemUnit unit) {
        this.unit = unit;
    }

    public LocalDate getBestBefore() {
        return bestBefore;
    }

    public void setBestBefore(LocalDate bestBefore) {
        this.bestBefore = bestBefore;
    }
}

package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.FoodItem;
import com.example.foodrescue.lot.FoodItemRequest;

final class FoodItemMapper {

    private FoodItemMapper() {
    }

    static FoodItem toEntity(FoodItemRequest request) {
        return new FoodItem(request.name(), request.quantity(), request.unit(), request.bestBefore());
    }
}

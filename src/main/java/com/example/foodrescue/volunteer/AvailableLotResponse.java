package com.example.foodrescue.volunteer;

import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.delivery.DestinationPointResponse;

public record AvailableLotResponse(LotResponse lot, Double distanceKm, DestinationPointResponse destination) {
}

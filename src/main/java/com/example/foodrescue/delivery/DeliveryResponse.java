package com.example.foodrescue.delivery;

import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.delivery.internal.Delivery;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record DeliveryResponse(
        UUID lotId,
        UUID volunteerId,
        UUID destinationPointId,
        LotStatus lotStatus,
        Instant pickedUpAt,
        BigDecimal pickupWeightKg,
        Instant deliveredAt,
        @com.fasterxml.jackson.annotation.JsonIgnore String confirmationCode,
        Instant confirmedAt,
        BigDecimal receivedWeightKg,
        boolean confirmationLocked) {

    public static DeliveryResponse from(Delivery delivery) {
        return new DeliveryResponse(
                delivery.getLot().getId(),
                delivery.getVolunteerId(),
                delivery.getDestinationPoint() == null ? null : delivery.getDestinationPoint().getId(),
                delivery.getLot().getStatus(),
                delivery.getPickedUpAt(),
                delivery.getPickupWeightKg(),
                delivery.getDeliveredAt(),
                null,
                delivery.getConfirmedAt(),
                delivery.getReceivedWeightKg(),
                delivery.isConfirmationLocked());
    }

    @Override
    public String toString() {
        return "DeliveryResponse["
                + "lotId="
                + lotId
                + ", volunteerId="
                + volunteerId
                + ", destinationPointId="
                + destinationPointId
                + ", lotStatus="
                + lotStatus
                + ", pickedUpAt="
                + pickedUpAt
                + ", pickupWeightKg="
                + pickupWeightKg
                + ", deliveredAt="
                + deliveredAt
                + ", confirmationCode="
                + (confirmationCode == null ? "null" : "[REDACTED]")
                + ", confirmedAt="
                + confirmedAt
                + ", receivedWeightKg="
                + receivedWeightKg
                + "]";
    }
}

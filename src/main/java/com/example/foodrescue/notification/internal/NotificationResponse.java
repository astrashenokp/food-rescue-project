package com.example.foodrescue.notification.internal;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, Type type, String payload, boolean read, Instant createdAt, UUID lotId) {
    public enum Type {LOT_STATUS_CHANGED, DELIVERY_STATUS_CHANGED}
}

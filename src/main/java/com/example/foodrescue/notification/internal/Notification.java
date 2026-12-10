package com.example.foodrescue.notification.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications", uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "user_id", "type"}))
class Notification {
    @Id
    private UUID id;
    @Column(name = "user_id", nullable = false)
    private UUID userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NotificationResponse.Type type;
    @Column(nullable = false)
    private String payload;
    @Column(name = "is_read", nullable = false)
    private boolean read;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    protected Notification() {
    }

    Notification(UUID userId, NotificationResponse.Type type, String payload, Instant createdAt, UUID eventId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.type = type;
        this.payload = payload;
        this.createdAt = createdAt;
        this.eventId = eventId;
    }

    NotificationResponse toResponse() {
        return new NotificationResponse(id, type, payload, read, createdAt);
    }

    void markRead() {
        read = true;
    }
}

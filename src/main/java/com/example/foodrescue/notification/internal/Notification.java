package com.example.foodrescue.notification.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

@Entity
@Table(name = "notifications", uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "user_id", "type"}))
class Notification {
    static final String LOT_REFERENCE_SEPARATOR = " · лот ";
    private static final Pattern LEGACY_LOT_REFERENCE = Pattern.compile(LOT_REFERENCE_SEPARATOR
            + "([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})\\z");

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
    @Column(name = "lot_id")
    private UUID lotId;

    protected Notification() {
    }

    Notification(UUID userId, NotificationResponse.Type type, String payload, Instant createdAt, UUID eventId,
                 UUID lotId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.type = type;
        this.payload = payload;
        this.createdAt = createdAt;
        this.eventId = eventId;
        this.lotId = lotId;
    }

    NotificationResponse toResponse() {
        return new NotificationResponse(id, type, payload, read, createdAt, lotId == null ? legacyLotId() : lotId);
    }

    void markRead() {
        read = true;
    }

    private UUID legacyLotId() {
        if (type != NotificationResponse.Type.LOT_STATUS_CHANGED
                && type != NotificationResponse.Type.DELIVERY_STATUS_CHANGED) {
            return null;
        }
        var match = LEGACY_LOT_REFERENCE.matcher(payload);
        return match.find() ? UUID.fromString(match.group(1)) : null;
    }
}

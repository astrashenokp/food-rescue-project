package com.example.foodrescue.notification.internal;

import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.LotStatusChangedEvent;
import com.example.foodrescue.security.UserDirectory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

import static com.example.foodrescue.notification.internal.Notification.LOT_REFERENCE_SEPARATOR;
import static com.example.foodrescue.notification.internal.NotificationResponse.Type.DELIVERY_STATUS_CHANGED;
import static com.example.foodrescue.notification.internal.NotificationResponse.Type.LOT_STATUS_CHANGED;

@Component
class NotificationListener {
    private final UserDirectory users;
    private final NotificationService service;
    private final NotificationRepository notifications;

    NotificationListener(UserDirectory users, NotificationService service, NotificationRepository notifications) {
        this.users = users;
        this.service = service;
        this.notifications = notifications;
    }

    @ApplicationModuleListener
    void on(LotStatusChangedEvent event) {
        if (event.fromStatus() == null && event.toStatus() == LotStatus.DRAFT) {
            return;
        }
        String description = switch (event.toStatus()) {
            case DRAFT -> event.fromStatus() == LotStatus.PENDING_MODERATION
                    ? "Лот не пройшов модерацію" : describe(LotStatus.DRAFT);
            case PUBLISHED -> event.fromStatus() == LotStatus.RESERVED
                    ? "Резерв знято" : describe(LotStatus.PUBLISHED);
            default -> describe(event.toStatus());
        };
        send(event.eventId(), event.donorOrgId(), UserDirectory.Role.DONOR, LOT_STATUS_CHANGED, description, event.lotId());
        send(event.eventId(), event.volunteerId(), UserDirectory.Role.VOLUNTEER, LOT_STATUS_CHANGED, description, event.lotId());
    }

    @ApplicationModuleListener
    void on(DeliveryMetricsEvent event) {
        switch (event.status()) {
            case DELIVERED, CONFIRMED, DISPUTED, FAILED -> {
                send(event.eventId(), event.recipientOrgId(), UserDirectory.Role.COORDINATOR,
                        DELIVERY_STATUS_CHANGED, describe(event.status()), event.lotId());
            }
            default -> {
                // Other lot statuses do not require a recipient notification.
            }
        }
    }

    private void send(UUID eventId, UUID profileId, UserDirectory.Role role,
                      NotificationResponse.Type type, String description, UUID lotId) {
        String payload = lotId == null ? description : description + LOT_REFERENCE_SEPARATOR + lotId;
        for (UUID userId : users.findEnabledUserIds(profileId, role)) {
            try {
                service.store(eventId, userId, type, payload, lotId);
            } catch (DataIntegrityViolationException ex) {
                if (!notifications.existsByEventIdAndUserIdAndType(eventId, userId, type)) {
                    throw ex;
                }
            }
        }
    }

    private static String describe(LotStatus status) {
        return switch (status) {
            case DRAFT -> "Чернетка";
            case PENDING_MODERATION -> "Лот очікує модерації";
            case PUBLISHED -> "Лот доступний для резервування";
            case RESERVED -> "Лот зарезервовано";
            case PICKED_UP -> "Лот передано волонтеру";
            case DELIVERED -> "Лот доставлено";
            case CONFIRMED -> "Отримання підтверджено";
            case DISPUTED -> "Отримання оскаржено";
            case EXPIRED -> "Вікно самовивозу завершилося";
            case CANCELLED -> "Лот скасовано";
            case FAILED -> "Доставка не відбулася";
        };
    }
}

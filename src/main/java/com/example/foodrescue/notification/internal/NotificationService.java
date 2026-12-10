package com.example.foodrescue.notification.internal;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.NotFoundException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    private final CurrentUser currentUser;
    private final Clock clock;

    NotificationService(NotificationRepository notifications, CurrentUser currentUser, Clock clock) {
        this.notifications = notifications;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public List<NotificationResponse> listOwn(boolean unreadOnly) {
        return notifications.findByUserIdOrderByCreatedAtDescIdDesc(requireUserId()).stream()
                .map(Notification::toResponse)
                .filter(notification -> !unreadOnly || !notification.read())
                .toList();
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional
    public void markOwnRead(UUID id) {
        notifications.findByIdAndUserId(id, requireUserId())
                .orElseThrow(() -> new NotFoundException("Сповіщення не знайдено"))
                .markRead();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void store(UUID eventId, UUID userId, NotificationResponse.Type type, String payload, UUID lotId) {
        if (!notifications.existsByEventIdAndUserIdAndType(eventId, userId, type)) {
            notifications.save(new Notification(userId, type, payload, clock.instant(), eventId, lotId));
        }
    }

    private UUID requireUserId() {
        UUID userId = currentUser.userId();
        if (userId == null) {
            throw new ForbiddenActionException("Не вдалося визначити обліковий запис");
        }
        return userId;
    }
}

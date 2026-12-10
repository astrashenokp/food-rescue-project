package com.example.foodrescue.notification.web;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.delivery.DeliveryResponse;
import com.example.foodrescue.delivery.DeliveryService;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.notification.internal.NotificationResponse;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
class NotificationLinks {
    private final CurrentUser currentUser;
    private final LotService lots;
    private final DeliveryService deliveries;

    NotificationLinks(CurrentUser currentUser, LotService lots, DeliveryService deliveries) {
        this.currentUser = currentUser;
        this.lots = lots;
        this.deliveries = deliveries;
    }

    Map<UUID, Link> forNotifications(List<NotificationResponse> notifications) {
        if (notifications.stream().noneMatch(notification -> notification.lotId() != null)) {
            return Map.of();
        }
        boolean donor = currentUser.hasRole("DONOR");
        String path = donor ? "/lots/" : "/deliveries/";
        Set<UUID> readable = (donor
                ? lots.findAll(null, null, null).stream().map(LotResponse::id)
                : readableDeliveryLotIds()).collect(Collectors.toSet());

        return notifications.stream()
                .filter(notification -> readable.contains(notification.lotId()))
                .collect(Collectors.toMap(NotificationResponse::id, notification -> Link.to(notification, path)));
    }

    private Stream<UUID> readableDeliveryLotIds() {
        if (currentUser.hasRole("VOLUNTEER")) {
            return Stream.concat(deliveries.getReservedLots().stream().map(LotResponse::id),
                    deliveries.getDeliveries().stream().map(DeliveryResponse::lotId));
        }
        if (currentUser.hasRole("COORDINATOR")) {
            return deliveries.getDeliveries().stream().map(DeliveryResponse::lotId);
        }
        return Stream.empty();
    }

    record Link(String href, String prefix, String label) {
        private static Link to(NotificationResponse notification, String path) {
            String lotId = notification.lotId().toString();
            String payload = notification.payload();
            int idStart = payload.length() - lotId.length();
            if (idStart >= 0 && payload.regionMatches(true, idStart, lotId, 0, lotId.length())) {
                return new Link(path + lotId, payload.substring(0, idStart), payload.substring(idStart));
            }
            return new Link(path + lotId, payload + " · лот ", lotId);
        }
    }
}

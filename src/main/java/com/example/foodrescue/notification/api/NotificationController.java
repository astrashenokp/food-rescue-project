package com.example.foodrescue.notification.api;

import com.example.foodrescue.notification.internal.NotificationResponse;
import com.example.foodrescue.notification.internal.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Сповіщення", description = "Сповіщення поточного користувача")
@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {
    private final NotificationService service;

    NotificationController(NotificationService service) {
        this.service = service;
    }

    @Operation(summary = "Список сповіщень")
    @GetMapping
    List<NotificationResponse> list(@RequestParam(defaultValue = "false") boolean unread) {
        return service.listOwn(unread);
    }

    @Operation(summary = "Позначити сповіщення прочитаним")
    @PostMapping("/{id}/read")
    ResponseEntity<Void> markRead(@PathVariable UUID id) {
        service.markOwnRead(id);
        return ResponseEntity.noContent().build();
    }
}

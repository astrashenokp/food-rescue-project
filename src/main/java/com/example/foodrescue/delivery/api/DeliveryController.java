package com.example.foodrescue.delivery.api;

import com.example.foodrescue.delivery.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Доставка", description = "Пункти призначення, самовивіз, доставка та підтвердження")
@RestController
@RequestMapping("/api/v1")
public class DeliveryController {

    private final DeliveryService deliveryService;

    public DeliveryController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @Operation(summary = "Створити пункт призначення")
    @PostMapping("/destination-points")
    public ResponseEntity<Void> createDestinationPoint(
            @Valid @RequestBody DestinationPointRequest request) {
        DestinationPointResponse point = deliveryService.createDestinationPoint(request);
        return ResponseEntity.created(URI.create("/api/v1/destination-points/" + point.id())).build();
    }

    @Operation(summary = "Список пунктів призначення")
    @GetMapping("/destination-points")
    public List<DestinationPointResponse> getDestinationPoints() {
        return deliveryService.getDestinationPoints();
    }

    @Operation(summary = "Отримати пункт призначення")
    @GetMapping("/destination-points/{id}")
    public DestinationPointResponse getDestinationPoint(@PathVariable UUID id) {
        return deliveryService.getDestinationPoint(id);
    }

    @Operation(summary = "Оновити пункт призначення")
    @PutMapping("/destination-points/{id}")
    public DestinationPointResponse updateDestinationPoint(
            @PathVariable UUID id, @Valid @RequestBody DestinationPointRequest request) {
        return deliveryService.updateDestinationPoint(id, request);
    }

    @Operation(summary = "Видалити пункт призначення")
    @DeleteMapping("/destination-points/{id}")
    public ResponseEntity<Void> deleteDestinationPoint(@PathVariable UUID id) {
        deliveryService.deleteDestinationPoint(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Список доставок")
    @GetMapping("/deliveries")
    public List<DeliveryResponse> getDeliveries() {
        return deliveryService.getDeliveries();
    }

    @Operation(summary = "Отримати доставку за лотом")
    @GetMapping("/deliveries/{lotId}")
    public DeliveryResponse getDelivery(@PathVariable UUID lotId) {
        return deliveryService.getDelivery(lotId);
    }

    @Operation(summary = "Отримати код підтвердження доставки")
    @GetMapping("/deliveries/{lotId}/confirmation-code")
    public ResponseEntity<ConfirmationCodeResponse> confirmationCode(@PathVariable UUID lotId) {
        return ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(deliveryService.getConfirmationCode(lotId));
    }

    @Operation(summary = "Зафіксувати самовивіз лота")
    @PostMapping("/lots/{id}/pickup")
    public DeliveryResponse pickup(@PathVariable UUID id, @Valid @RequestBody PickupRequest request) {
        return deliveryService.pickup(id, request);
    }

    @Operation(summary = "Зафіксувати доставку лота")
    @PostMapping("/lots/{id}/delivery")
    public DeliveryResponse deliver(
            @PathVariable UUID id, @Valid @RequestBody DeliveryRequest request) {
        return deliveryService.deliver(id, request);
    }

    @Operation(summary = "Підтвердити отримання кодом")
    @PostMapping("/lots/{id}/confirmation")
    public DeliveryResponse confirm(
            @PathVariable UUID id, @Valid @RequestBody ConfirmationRequest request) {
        return deliveryService.confirm(id, request);
    }

    @Operation(summary = "Історія статусів лота")
    @GetMapping("/lots/{id}/history")
    public List<StatusHistoryResponse> getHistory(@PathVariable UUID id) {
        return deliveryService.getHistory(id);
    }
}

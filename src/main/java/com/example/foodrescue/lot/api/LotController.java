package com.example.foodrescue.lot.api;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.ApprovalRequest;
import com.example.foodrescue.lot.LotRequest;
import com.example.foodrescue.lot.LotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Tag(name = "Лоти", description = "Життєвий цикл лотів їжі")
@RestController
@RequestMapping("/api/v1/lots")
public class LotController {

    private final LotService lotService;

    public LotController(LotService lotService) {
        this.lotService = lotService;
    }

    @Operation(summary = "Створити лот")
    @PostMapping
    public ResponseEntity<Void> create(@Valid @RequestBody LotRequest request) {
        LotResponse lot = lotService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/lots/" + lot.id())).build();
    }

    @Operation(summary = "Список лотів")
    @GetMapping
    public List<LotResponse> findAll(
            @RequestParam(required = false) LotStatus status,
            @RequestParam(required = false) FoodCategory category,
            @RequestParam(required = false) UUID donorOrgId) {
        return lotService.findAll(status, category, donorOrgId);
    }

    @Operation(summary = "Отримати лот")
    @GetMapping("/{id}")
    public LotResponse getById(@PathVariable UUID id) {
        return lotService.getById(id);
    }

    @Operation(summary = "Оновити лот")
    @PutMapping("/{id}")
    public LotResponse update(@PathVariable UUID id, @Valid @RequestBody LotRequest request) {
        return lotService.update(id, request);
    }

    @Operation(summary = "Видалити чернетку лота")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        lotService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Опублікувати лот")
    @PostMapping("/{id}/publication")
    public LotResponse publish(@PathVariable UUID id) {
        return lotService.publish(id);
    }

    @Operation(summary = "Скасувати лот")
    @PostMapping("/{id}/cancellation")
    public LotResponse cancel(@PathVariable UUID id) {
        return lotService.cancel(id);
    }

    @Operation(summary = "Схвалити лот на модерації")
    @PostMapping("/{id}/approval")
    public LotResponse approve(@PathVariable UUID id, @Valid @RequestBody ApprovalRequest request) {
        return lotService.approve(id, request);
    }
}

package com.example.foodrescue.volunteer.api;

import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.volunteer.AvailableLotResponse;
import com.example.foodrescue.volunteer.PreferredPointResponse;
import com.example.foodrescue.volunteer.VolunteerRequest;
import com.example.foodrescue.volunteer.VolunteerResponse;
import com.example.foodrescue.volunteer.VolunteerService;
import com.example.foodrescue.volunteer.VolunteerSettings;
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

@Tag(name = "Волонтери", description = "Профілі волонтерів, резервування лотів і улюблені пункти")
@RestController
@RequestMapping("/api/v1")
public class VolunteerController {

    private final VolunteerService volunteerService;

    public VolunteerController(VolunteerService volunteerService) {
        this.volunteerService = volunteerService;
    }

    @Operation(summary = "Створити профіль волонтера")
    @PostMapping("/volunteers")
    public ResponseEntity<Void> create(@Valid @RequestBody VolunteerRequest request) {
        VolunteerResponse response = volunteerService.create(request);
        URI location = URI.create("/api/v1/volunteers/" + response.id());
        return ResponseEntity.created(location).build();
    }

    @Operation(summary = "Список волонтерів")
    @GetMapping("/volunteers")
    public List<VolunteerResponse> getAll() {
        return volunteerService.getAll();
    }

    @Operation(summary = "Отримати волонтера")
    @GetMapping("/volunteers/{id}")
    public VolunteerResponse getById(@PathVariable UUID id) {
        return volunteerService.getById(id);
    }

    @Operation(summary = "Оновити волонтера")
    @PutMapping("/volunteers/{id}")
    public VolunteerResponse update(@PathVariable UUID id, @Valid @RequestBody VolunteerRequest request) {
        return volunteerService.update(id, request);
    }

    @Operation(summary = "Оновити налаштування волонтера")
    @PutMapping("/volunteers/{id}/settings")
    public VolunteerResponse updateSettings(@PathVariable UUID id, @Valid @RequestBody VolunteerSettings settings) {
        return volunteerService.updateSettings(id, settings);
    }

    @Operation(summary = "Видалити волонтера")
    @DeleteMapping("/volunteers/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        volunteerService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Зарезервувати лот")
    @PostMapping("/lots/{id}/reservation")
    public ResponseEntity<Void> reserve(@PathVariable UUID id) {
        volunteerService.reserve(id);
        URI location = URI.create("/api/v1/lots/" + id + "/reservation");
        return ResponseEntity.created(location).build();
    }

    @Operation(summary = "Скасувати резервування лота")
    @DeleteMapping("/lots/{id}/reservation")
    public ResponseEntity<Void> cancelReservation(@PathVariable UUID id) {
        volunteerService.cancelReservation(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Доступні для резервування лоти")
    @GetMapping(value = "/lots", params = "view=available")
    public List<AvailableLotResponse> availableLots(@RequestParam(required = false) FoodCategory category,
                                                    @RequestParam(required = false) UUID donorOrgId) {
        return volunteerService.searchAvailableLots().stream()
                .filter(result -> category == null || result.lot().category() == category)
                .filter(result -> donorOrgId == null || donorOrgId.equals(result.lot().donorOrgId()))
                .toList();
    }

    @Operation(summary = "Список улюблених пунктів волонтера")
    @GetMapping("/volunteers/{id}/preferred-points")
    public List<PreferredPointResponse> getPreferredPoints(@PathVariable UUID id) {
        return volunteerService.getPreferredPoints(id);
    }

    @Operation(summary = "Додати улюблений пункт")
    @PutMapping("/volunteers/{id}/preferred-points/{pointId}")
    public PreferredPointResponse addPreferredPoint(@PathVariable UUID id,
                                                    @PathVariable UUID pointId) {
        return volunteerService.addPreferredPoint(id, pointId);
    }

    @Operation(summary = "Видалити улюблений пункт")
    @DeleteMapping("/volunteers/{id}/preferred-points/{pointId}")
    public ResponseEntity<Void> removePreferredPoint(@PathVariable UUID id,
                                                     @PathVariable UUID pointId) {
        volunteerService.removePreferredPoint(id, pointId);
        return ResponseEntity.noContent().build();
    }
}

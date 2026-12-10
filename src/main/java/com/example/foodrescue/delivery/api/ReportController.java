package com.example.foodrescue.delivery.api;

import com.example.foodrescue.delivery.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Звіти", description = "Звіти про доставки")
@RestController
@RequestMapping("/api/v1/reports")
@PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
public class ReportController {
    private final DeliveryReportService service;

    public ReportController(DeliveryReportService service) {
        this.service = service;
    }

    @Operation(summary = "Список звітів")
    @GetMapping
    public List<MonthlyReportResponse> list(@RequestParam String period) {
        return service.findReports(period);
    }

    @Operation(summary = "Отримати звіт")
    @GetMapping("/{id}")
    public MonthlyReportResponse get(@PathVariable UUID id) {
        return service.getReport(id);
    }

    @Operation(summary = "Завантажити звіт у форматі CSV")
    @GetMapping("/{id}/csv")
    public ResponseEntity<byte[]> csv(@PathVariable UUID id) {
        return csvResponse(id, service.exportCsv(id));
    }

    @Operation(summary = "Сформувати звіт")
    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN')")
    public ReportGenerationResponse generate(@Valid @RequestBody GenerateReportRequest request) {
        return service.generate(request.period());
    }

    public static ResponseEntity<byte[]> csvResponse(UUID id, byte[] bytes) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"food-rescue-report-" + id + ".csv\"")
                .body(bytes);
    }
}

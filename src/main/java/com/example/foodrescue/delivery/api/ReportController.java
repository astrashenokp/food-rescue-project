package com.example.foodrescue.delivery.api;

import com.example.foodrescue.delivery.DeliveryReportService;
import com.example.foodrescue.delivery.GenerateReportRequest;
import com.example.foodrescue.delivery.MonthlyReportResponse;
import com.example.foodrescue.delivery.ReportGenerationResponse;
import com.example.foodrescue.delivery.http.ReportCsvResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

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
        return ReportCsvResponse.of(id, service.exportCsv(id));
    }

    @Operation(summary = "Сформувати звіт")
    @PostMapping("/generate")
    @PreAuthorize("hasRole('ADMIN')")
    public ReportGenerationResponse generate(@Valid @RequestBody GenerateReportRequest request) {
        return service.generate(request.period());
    }
}

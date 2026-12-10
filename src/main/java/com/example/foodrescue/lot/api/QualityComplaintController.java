package com.example.foodrescue.lot.api;

import com.example.foodrescue.lot.ComplaintReviewRequest;
import com.example.foodrescue.lot.QualityComplaintRequest;
import com.example.foodrescue.lot.QualityComplaintResponse;
import com.example.foodrescue.lot.QualityComplaintService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Tag(name = "Скарги на якість", description = "Скарги фондів на якість отриманої їжі")
@RestController
@RequestMapping("/api/v1/quality-complaints")
public class QualityComplaintController {

    private final QualityComplaintService complaintService;

    public QualityComplaintController(QualityComplaintService complaintService) {
        this.complaintService = complaintService;
    }

    @Operation(summary = "Подати скаргу на якість")
    @PostMapping
    public ResponseEntity<Void> submit(@Valid @RequestBody QualityComplaintRequest request) {
        QualityComplaintResponse complaint = complaintService.submit(request);
        return ResponseEntity.created(URI.create("/api/v1/quality-complaints/" + complaint.id())).build();
    }

    @Operation(summary = "Список скарг")
    @GetMapping
    public List<QualityComplaintResponse> findAll() {
        return complaintService.findAll();
    }

    @Operation(summary = "Отримати скаргу")
    @GetMapping("/{id}")
    public QualityComplaintResponse getById(@PathVariable UUID id) {
        return complaintService.getById(id);
    }

    @Operation(summary = "Розглянути скаргу")
    @PostMapping("/{id}/review")
    public QualityComplaintResponse review(@PathVariable UUID id, @Valid @RequestBody ComplaintReviewRequest request) {
        return complaintService.review(id, request);
    }
}

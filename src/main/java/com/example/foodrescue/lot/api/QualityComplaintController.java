package com.example.foodrescue.lot.api;

import com.example.foodrescue.lot.ComplaintReviewRequest;
import com.example.foodrescue.lot.QualityComplaintRequest;
import com.example.foodrescue.lot.QualityComplaintResponse;
import com.example.foodrescue.lot.QualityComplaintService;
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

@RestController
@RequestMapping("/api/v1/quality-complaints")
public class QualityComplaintController {

    private final QualityComplaintService complaintService;

    public QualityComplaintController(QualityComplaintService complaintService) {
        this.complaintService = complaintService;
    }

    @PostMapping
    public ResponseEntity<Void> submit(@Valid @RequestBody QualityComplaintRequest request) {
        QualityComplaintResponse complaint = complaintService.submit(request);
        return ResponseEntity.created(URI.create("/api/v1/quality-complaints/" + complaint.id())).build();
    }

    @GetMapping
    public List<QualityComplaintResponse> findAll() {
        return complaintService.findAll();
    }

    @GetMapping("/{id}")
    public QualityComplaintResponse getById(@PathVariable UUID id) {
        return complaintService.getById(id);
    }

    @PostMapping("/{id}/review")
    public QualityComplaintResponse review(@PathVariable UUID id, @Valid @RequestBody ComplaintReviewRequest request) {
        return complaintService.review(id, request);
    }
}

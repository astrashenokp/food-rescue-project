package com.example.foodrescue.lot;

import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;
import java.util.UUID;

public interface QualityComplaintService {

    @PreAuthorize("hasRole('COORDINATOR')")
    QualityComplaintResponse submit(QualityComplaintRequest request);

    @PreAuthorize("hasAnyRole('ADMIN', 'COORDINATOR', 'DONOR')")
    List<QualityComplaintResponse> findAll();

    @PreAuthorize("hasAnyRole('ADMIN', 'COORDINATOR', 'DONOR')")
    QualityComplaintResponse getById(UUID id);

    @PreAuthorize("hasRole('ADMIN')")
    QualityComplaintResponse review(UUID id, ComplaintReviewRequest request);
}

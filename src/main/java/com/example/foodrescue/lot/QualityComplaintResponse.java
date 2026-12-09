package com.example.foodrescue.lot;

import java.time.Instant;
import java.util.UUID;

public record QualityComplaintResponse(
        UUID id, UUID lotId, UUID fundOrgId, UUID donorOrgId, String description,
        ComplaintStatus status, Instant createdAt, Instant reviewedAt, String reviewComment) {
}

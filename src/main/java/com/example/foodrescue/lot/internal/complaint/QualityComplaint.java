package com.example.foodrescue.lot.internal.complaint;

import com.example.foodrescue.lot.ComplaintStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "quality_complaints",
        uniqueConstraints = @UniqueConstraint(name = "uk_complaint_lot_fund", columnNames = {"lotId", "fundOrgId"}))
public class QualityComplaint {

    @Id
    private UUID id;

    @Version
    private Long version;

    @Column(nullable = false)
    private UUID lotId;

    @Column(nullable = false)
    private UUID fundOrgId;

    @Column(nullable = false)
    private UUID donorOrgId;

    @Column(nullable = false, length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComplaintStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private UUID createdByUserId;

    private Instant reviewedAt;

    private UUID reviewedByUserId;

    @Column(length = 300)
    private String reviewComment;

    protected QualityComplaint() {
    }

    public QualityComplaint(UUID id, UUID lotId, UUID fundOrgId, UUID donorOrgId, String description,
                            Instant createdAt, UUID createdByUserId) {
        this.id = id;
        this.lotId = lotId;
        this.fundOrgId = fundOrgId;
        this.donorOrgId = donorOrgId;
        this.description = description;
        this.status = ComplaintStatus.NEW;
        this.createdAt = createdAt;
        this.createdByUserId = createdByUserId;
    }

    public void review(boolean confirmed, String comment, Instant reviewedAt, UUID reviewedByUserId) {
        this.status = confirmed ? ComplaintStatus.CONFIRMED : ComplaintStatus.REJECTED;
        this.reviewComment = comment;
        this.reviewedAt = reviewedAt;
        this.reviewedByUserId = reviewedByUserId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getLotId() {
        return lotId;
    }

    public UUID getFundOrgId() {
        return fundOrgId;
    }

    public UUID getDonorOrgId() {
        return donorOrgId;
    }

    public String getDescription() {
        return description;
    }

    public ComplaintStatus getStatus() {
        return status;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public UUID getReviewedByUserId() {
        return reviewedByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getReviewComment() {
        return reviewComment;
    }
}

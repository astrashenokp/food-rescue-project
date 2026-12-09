package com.example.foodrescue.lot.internal.complaint;

import com.example.foodrescue.lot.ComplaintStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface QualityComplaintRepository extends JpaRepository<QualityComplaint, UUID> {

    boolean existsByLotIdAndFundOrgId(UUID lotId, UUID fundOrgId);

    List<QualityComplaint> findAllByOrderByCreatedAtDesc();

    List<QualityComplaint> findAllByFundOrgIdOrderByCreatedAtDesc(UUID fundOrgId);

    List<QualityComplaint> findAllByDonorOrgIdOrderByCreatedAtDesc(UUID donorOrgId);

    long countByDonorOrgId(UUID donorOrgId);

    long countByDonorOrgIdAndStatusAndReviewedAtAfter(UUID donorOrgId, ComplaintStatus status, Instant since);

    long countByDonorOrgIdAndStatus(UUID donorOrgId, ComplaintStatus status);
}

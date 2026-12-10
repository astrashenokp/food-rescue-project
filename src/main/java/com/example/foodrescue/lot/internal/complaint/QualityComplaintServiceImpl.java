package com.example.foodrescue.lot.internal.complaint;

import com.example.foodrescue.common.AuditAction;
import com.example.foodrescue.common.ConflictException;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.OrganizationAccess;
import com.example.foodrescue.lot.ComplaintReviewRequest;
import com.example.foodrescue.lot.ComplaintStatus;
import com.example.foodrescue.lot.QualityComplaintRequest;
import com.example.foodrescue.lot.QualityComplaintResponse;
import com.example.foodrescue.lot.QualityComplaintService;
import com.example.foodrescue.lot.internal.LotAccess;
import com.example.foodrescue.lot.internal.exception.ComplaintNotFoundException;
import com.example.foodrescue.lot.internal.exception.DeliveryNotReceivedException;
import com.example.foodrescue.lot.internal.exception.DuplicateComplaintException;
import com.example.foodrescue.lot.internal.projection.ReceivedDelivery;
import com.example.foodrescue.lot.internal.projection.ReceivedDeliveryRepository;
import com.example.foodrescue.lot.internal.statistics.DonorStatisticsCache;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class QualityComplaintServiceImpl implements QualityComplaintService {

    private final QualityComplaintRepository complaintRepository;
    private final ReceivedDeliveryRepository receivedDeliveryRepository;
    private final OrganizationAccess organizationAccess;
    private final LotAccess lotAccess;
    private final CurrentUser currentUser;
    private final Clock clock;

    public QualityComplaintServiceImpl(QualityComplaintRepository complaintRepository,
                                       ReceivedDeliveryRepository receivedDeliveryRepository,
                                       OrganizationAccess organizationAccess,
                                       LotAccess lotAccess,
                                       CurrentUser currentUser,
                                       Clock clock) {
        this.complaintRepository = complaintRepository;
        this.receivedDeliveryRepository = receivedDeliveryRepository;
        this.organizationAccess = organizationAccess;
        this.lotAccess = lotAccess;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @CacheEvict(cacheNames = DonorStatisticsCache.NAME, allEntries = true)
    @Override
    @AuditAction(action = "CREATE_QUALITY_COMPLAINT")
    @Transactional
    public QualityComplaintResponse submit(QualityComplaintRequest request) {
        UUID fundId = currentUser.profileId();
        if (fundId == null || !organizationAccess.isVerifiedFund(fundId)) {
            throw new ForbiddenActionException("Скаргу може подати лише верифікований фонд");
        }
        ReceivedDelivery delivery = receivedDeliveryRepository.findById(request.lotId())
                .orElseThrow(() -> new DeliveryNotReceivedException(request.lotId()));
        if (!fundId.equals(delivery.getRecipientOrgId())) {
            throw new ForbiddenActionException("Доставку отримав інший фонд");
        }
        if (complaintRepository.existsByLotIdAndFundOrgId(request.lotId(), fundId)) {
            throw new DuplicateComplaintException(request.lotId());
        }
        QualityComplaint complaint = new QualityComplaint(UUID.randomUUID(), request.lotId(), fundId,
                delivery.getDonorOrgId(), request.description(), Instant.now(clock), currentUser.userId());
        try {
            return toResponse(complaintRepository.saveAndFlush(complaint));
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateComplaintException(request.lotId());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<QualityComplaintResponse> findAll() {
        return visible().stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public QualityComplaintResponse getById(UUID id) {
        QualityComplaint complaint = complaintRepository.findById(id)
                .orElseThrow(() -> new ComplaintNotFoundException(id));
        if (!canSee(complaint)) {
            throw new ForbiddenActionException("Немає доступу до цієї скарги");
        }
        return toResponse(complaint);
    }

    @CacheEvict(cacheNames = DonorStatisticsCache.NAME, allEntries = true)
    @Override
    @AuditAction(action = "REVIEW_QUALITY_COMPLAINT")
    @Transactional
    public QualityComplaintResponse review(UUID id, ComplaintReviewRequest request) {
        QualityComplaint complaint = complaintRepository.findById(id)
                .orElseThrow(() -> new ComplaintNotFoundException(id));
        if (complaint.getStatus() != ComplaintStatus.NEW) {
            throw new ConflictException("Скаргу " + id + " вже розглянуто");
        }
        complaint.review(Boolean.TRUE.equals(request.confirmed()), request.comment(),
                Instant.now(clock), currentUser.userId());
        return toResponse(complaintRepository.save(complaint));
    }

    private List<QualityComplaint> visible() {
        UUID profileId = currentUser.profileId();
        if (lotAccess.hasRole("ADMIN")) {
            return complaintRepository.findAllByOrderByCreatedAtDesc();
        }
        if (profileId == null) {
            return List.of();
        }
        if (lotAccess.hasRole("COORDINATOR")) {
            return complaintRepository.findAllByFundOrgIdOrderByCreatedAtDesc(profileId);
        }
        return complaintRepository.findAllByDonorOrgIdOrderByCreatedAtDesc(profileId);
    }

    private boolean canSee(QualityComplaint complaint) {
        UUID profileId = currentUser.profileId();
        if (lotAccess.hasRole("ADMIN")) {
            return true;
        }
        if (profileId == null) {
            return false;
        }
        if (lotAccess.hasRole("COORDINATOR")) {
            return profileId.equals(complaint.getFundOrgId());
        }
        return profileId.equals(complaint.getDonorOrgId());
    }

    private QualityComplaintResponse toResponse(QualityComplaint complaint) {
        return new QualityComplaintResponse(complaint.getId(), complaint.getLotId(), complaint.getFundOrgId(),
                complaint.getDonorOrgId(), complaint.getDescription(), complaint.getStatus(),
                complaint.getCreatedAt(), complaint.getReviewedAt(), complaint.getReviewComment());
    }
}

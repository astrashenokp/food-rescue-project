package com.example.foodrescue.lot.internal;

import com.example.foodrescue.common.*;
import com.example.foodrescue.lot.ApprovalRequest;
import com.example.foodrescue.lot.LotRequest;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.lot.internal.exception.DonorNotVerifiedException;
import com.example.foodrescue.lot.internal.exception.InvalidPickupWindowException;
import com.example.foodrescue.lot.internal.exception.LotNotDraftException;
import com.example.foodrescue.lot.internal.statistics.DonorStatisticsCache;
import com.example.foodrescue.lot.internal.strategy.PickupWindowStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class LotServiceImpl implements LotService {

    private static final Logger log = LoggerFactory.getLogger(LotServiceImpl.class);

    private final LotRepository lotRepository;
    private final LotStatusChanger statusChanger;
    private final LotAccess lotAccess;
    private final OrganizationAccess organizationAccess;
    private final ModerationPolicy moderationPolicy;
    private final Map<FoodCategory, PickupWindowStrategy> pickupWindowStrategies = new EnumMap<>(FoodCategory.class);
    private final Clock clock;

    public LotServiceImpl(LotRepository lotRepository,
                          LotStatusChanger statusChanger,
                          LotAccess lotAccess,
                          OrganizationAccess organizationAccess,
                          ModerationPolicy moderationPolicy,
                          List<PickupWindowStrategy> pickupWindowStrategies,
                          Clock clock) {
        this.lotRepository = lotRepository;
        this.statusChanger = statusChanger;
        this.lotAccess = lotAccess;
        this.organizationAccess = organizationAccess;
        this.moderationPolicy = moderationPolicy;
        pickupWindowStrategies.forEach(strategy -> this.pickupWindowStrategies.put(strategy.category(), strategy));
        this.clock = clock;
    }

    @Override
    @AuditAction(action = "CREATE_LOT")
    @Transactional
    public LotResponse create(LotRequest request) {
        lotAccess.requireOwnOrganization(request.donorOrgId());
        Instant now = Instant.now(clock);
        validatePickupWindow(request, now);

        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(request.donorOrgId());
        applyRequest(lot, request);
        lot.setCreatedAt(now);
        lot.setStatus(LotStatus.DRAFT);
        FoodLot saved = lotRepository.save(lot);
        statusChanger.recordCreation(saved, "Лот створено");
        return LotResponse.from(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LotResponse> findAll(LotStatus status, FoodCategory category, UUID donorOrgId) {
        log.debug("Завантаження списку лотів");
        return visibleLots(status).stream()
                .filter(lotAccess::canView)
                .filter(lot -> category == null || lot.getCategory() == category)
                .filter(lot -> donorOrgId == null || donorOrgId.equals(lot.getDonorOrgId()))
                .map(LotResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LotResponse getById(UUID id) {
        FoodLot lot = findWithItems(id);
        lotAccess.requireView(lot);
        return LotResponse.from(lot);
    }

    @Override
    @AuditAction(action = "UPDATE_LOT")
    @Transactional
    public LotResponse update(UUID id, LotRequest request) {
        FoodLot lot = findWithItems(id);
        lotAccess.requireOwner(lot);
        lotAccess.requireOwnOrganization(request.donorOrgId());
        if (lot.getStatus() != LotStatus.DRAFT) {
            throw new LotNotDraftException(id);
        }
        validatePickupWindow(request, Instant.now(clock));
        applyRequest(lot, request);
        return LotResponse.from(lotRepository.save(lot));
    }

    @CacheEvict(cacheNames = DonorStatisticsCache.NAME, allEntries = true)
    @Override
    @Transactional
    public void delete(UUID id) {
        FoodLot lot = lotRepository.findById(id).orElseThrow(() -> new LotNotFoundException(id));
        lotAccess.requireOwner(lot);
        if (lot.getStatus() != LotStatus.DRAFT) {
            throw new LotNotDraftException(id);
        }
        lotRepository.delete(lot);
    }

    @Override
    @AuditAction(action = "PUBLISH_LOT")
    @Transactional
    public LotResponse publish(UUID id) {
        FoodLot lot = findWithItems(id);
        lotAccess.requireOwner(lot);
        requireVerifiedDonor(lot);
        validatePublishable(lot);
        LotStatus target = moderationPolicy.requiresModeration(lot.getDonorOrgId())
                ? LotStatus.PENDING_MODERATION
                : LotStatus.PUBLISHED;

        statusChanger.transition(lot, target, "Публікація лоту");

        if (target == LotStatus.PUBLISHED) {
            lot.setPublishedAt(Instant.now(clock));
        }
        return LotResponse.from(lotRepository.save(lot));
    }

    @Override
    @AuditAction(action = "CANCEL_LOT")
    @Transactional
    public LotResponse cancel(UUID id, String reason) {
        FoodLot lot = findWithItems(id);
        lotAccess.requireOwner(lot);
        String comment = "Скасовано донором";
        if (reason != null && !reason.isBlank()) {
            if (reason.strip().length() > 250) {
                throw new BusinessRuleException("Причина скасування має містити не більше 250 символів");
            }
            comment += ": " + reason.strip();
        } else if (lot.getStatus() == LotStatus.RESERVED) {
            throw new BusinessRuleException("Вкажіть причину скасування зарезервованого лота");
        }
        statusChanger.transition(lot, LotStatus.CANCELLED, comment);
        lot.clearReservation();
        return LotResponse.from(lotRepository.save(lot));
    }

    @Override
    @AuditAction(action = "APPROVE_LOT")
    @Transactional
    public LotResponse approve(UUID id, ApprovalRequest request) {
        FoodLot lot = findWithItems(id);
        if (lot.getStatus() != LotStatus.PENDING_MODERATION) {
            throw new InvalidLotStateException("Лот " + id + " не очікує модерації");
        }
        LotStatus target = Boolean.TRUE.equals(request.approved()) ? LotStatus.PUBLISHED : LotStatus.DRAFT;
        if (target == LotStatus.PUBLISHED) {
            requireVerifiedDonor(lot);
            validatePublishable(lot);
        }
        String comment = request.comment() != null ? request.comment() : "Рішення модератора";

        statusChanger.transition(lot, target, comment);

        if (target == LotStatus.PUBLISHED) {
            lot.setPublishedAt(Instant.now(clock));
        }
        return LotResponse.from(lotRepository.save(lot));
    }

    @Override
    @Transactional
    public int expireOverdue() {
        List<FoodLot> overdue = lotRepository.findByStatusAndPickupToBefore(LotStatus.PUBLISHED, Instant.now(clock));
        overdue.forEach(lot -> statusChanger.transition(lot, LotStatus.EXPIRED, "Вікно самовивозу минуло"));
        lotRepository.saveAll(overdue);
        return overdue.size();
    }

    private List<FoodLot> visibleLots(LotStatus status) {
        if (lotAccess.hasRole("DONOR")) {
            UUID profileId = lotAccess.profileId();
            if (profileId == null) {
                return List.of();
            }
            return lotRepository.findAllByDonorOrgIdWithItems(profileId).stream()
                    .filter(lot -> status == null || lot.getStatus() == status)
                    .toList();
        }
        if (lotAccess.hasRole("COORDINATOR")) {
            return lotAccess.receivedLotIds().stream()
                    .map(lotRepository::findByIdWithItems)
                    .flatMap(Optional::stream)
                    .filter(lot -> status == null || lot.getStatus() == status)
                    .toList();
        }
        return status == null ? lotRepository.findAllWithItems() : lotRepository.findAllByStatusWithItems(status);
    }

    private void validatePublishable(FoodLot lot) {
        if (lot.getItems().isEmpty()) {
            throw new BusinessRuleException("Лот повинен містити хоча б один продукт");
        }
        if (!lot.getPickupTo().isAfter(Instant.now(clock))) {
            throw new InvalidPickupWindowException("Вікно самовивозу вже завершилося");
        }
        if (lot.hasExpiredItemsAt(lot.getPickupTo())) {
            throw new BusinessRuleException("Строк придатності продуктів не покриває вікно самовивозу");
        }
    }

    private void requireVerifiedDonor(FoodLot lot) {
        if (!organizationAccess.isVerifiedDonor(lot.getDonorOrgId())) {
            throw new DonorNotVerifiedException();
        }
    }

    private FoodLot findWithItems(UUID id) {
        return lotRepository.findByIdWithItems(id).orElseThrow(() -> new LotNotFoundException(id));
    }

    private void validatePickupWindow(LotRequest request, Instant now) {
        Instant from = request.pickupFrom();
        Instant to = request.pickupTo();

        if (!to.isAfter(from)) {
            throw new InvalidPickupWindowException("pickupTo має бути пізніше за pickupFrom");
        }
        if (!from.isAfter(now)) {
            throw new InvalidPickupWindowException("pickupFrom має бути в майбутньому");
        }

        PickupWindowStrategy strategy = pickupWindowStrategies.get(request.category());
        if (strategy == null) {
            throw new IllegalStateException("Немає стратегії вікна самовивозу для категорії " + request.category());
        }
        if (Duration.between(from, to).compareTo(Duration.ofMinutes(strategy.minWindowMinutes())) < 0) {
            throw new InvalidPickupWindowException("Вікно самовивозу для категорії " + request.category()
                    + " має бути щонайменше " + strategy.minWindowMinutes() + " хв");
        }
    }

    private void applyRequest(FoodLot lot, LotRequest request) {
        CoordinatesCheck.requirePair(request.pickupLatitude(), request.pickupLongitude());
        lot.setPickupLatitude(request.pickupLatitude());
        lot.setPickupLongitude(request.pickupLongitude());
        lot.setTitle(request.title());
        lot.setCategory(request.category());
        lot.replaceItems(request.items().stream().map(FoodItemMapper::toEntity).toList());
        lot.setTotalWeightKg(request.totalWeightKg());
        lot.setStorageCondition(request.storageCondition());
        lot.setPickupAddress(request.pickupAddress());
        lot.setPickupFrom(request.pickupFrom());
        lot.setPickupTo(request.pickupTo());
    }
}

package com.example.foodrescue.delivery.internal;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.*;
import com.example.foodrescue.delivery.internal.exception.*;
import com.example.foodrescue.delivery.internal.strategy.WeightToleranceStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Validated
public class DeliveryServiceImpl implements DeliveryService {
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String ROLE_DONOR = "DONOR";
    private static final String ROLE_COORDINATOR = "COORDINATOR";
    private static final String ROLE_VOLUNTEER = "VOLUNTEER";

    private static final Logger log = LoggerFactory.getLogger(DeliveryServiceImpl.class);

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final SecureRandom CODE_RANDOM = new SecureRandom();

    private final LotRepository lotRepository;
    private final LotStatusChanger statusChanger;
    private final StatusHistoryRecorder historyRecorder;
    private final DestinationPointRepository destinationPointRepository;
    private final DeliveryRepository deliveryRepository;
    private final Map<FoodCategory, WeightToleranceStrategy> weightToleranceStrategies =
            new EnumMap<>(FoodCategory.class);
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final Duration transitTimeout;
    private final ObjectProvider<OrganizationAccess> organizations;
    private final DeliveryAccess access;

    public DeliveryServiceImpl(
            LotRepository lotRepository,
            LotStatusChanger statusChanger,
            StatusHistoryRecorder historyRecorder,
            DestinationPointRepository destinationPointRepository,
            DeliveryRepository deliveryRepository,
            List<WeightToleranceStrategy> weightToleranceStrategies,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            DeliveryAccess access,
            @Value("${foodrescue.scheduling.transit-timeout}") Duration transitTimeout,
            ObjectProvider<OrganizationAccess> organizations) {
        this.lotRepository = lotRepository;
        this.statusChanger = statusChanger;
        this.historyRecorder = historyRecorder;
        this.destinationPointRepository = destinationPointRepository;
        this.deliveryRepository = deliveryRepository;
        weightToleranceStrategies.forEach(
                strategy -> this.weightToleranceStrategies.put(strategy.category(), strategy));
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.transitTimeout = transitTimeout;
        this.organizations = organizations;
        this.access = access;
    }

    @Override
    @AuditAction(action = "CREATE_DESTINATION_POINT")
    @Transactional
    public DestinationPointResponse createDestinationPoint(DestinationPointRequest request) {
        access.require(access.hasRole(ROLE_COORDINATOR) && access.owns(request.organizationId()));
        requireVerifiedFund(request.organizationId());
        if (destinationPointRepository.existsByName(request.name())) {
            throw new DuplicateDestinationPointException(request.name());
        }

        DestinationPoint point =
                new DestinationPoint(
                        UUID.randomUUID(),
                        request.organizationId(),
                        request.name(),
                        request.address(),
                        request.workingHours(),
                        request.acceptedCategories());

        return DestinationPointResponse.from(destinationPointRepository.save(point));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DestinationPointResponse> getDestinationPoints() {
        return destinationPointRepository.findAllWithCategories().stream()
                .filter(point -> !access.hasRole(ROLE_COORDINATOR) || access.owns(point.getOrganizationId()))
                .map(DestinationPointResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DestinationPointResponse getDestinationPoint(UUID id) {
        log.debug("Завантаження пункту призначення");
        DestinationPoint point =
                destinationPointRepository
                        .findByIdWithCategories(id)
                        .orElseThrow(() -> new DestinationPointNotFoundException(id));
        if (access.hasRole(ROLE_COORDINATOR)) access.requireFundOwner(point);
        return DestinationPointResponse.from(point);
    }

    @Override
    @Transactional
    public DestinationPointResponse updateDestinationPoint(UUID id, DestinationPointRequest request) {
        DestinationPoint point =
                destinationPointRepository
                        .findByIdWithCategories(id)
                        .orElseThrow(() -> new DestinationPointNotFoundException(id));

        access.requireFundOwner(point);
        access.require(point.getOrganizationId().equals(request.organizationId()));
        requireVerifiedFund(point.getOrganizationId());
        if (destinationPointRepository.existsByNameAndIdNot(request.name(), id)) {
            throw new DuplicateDestinationPointException(request.name());
        }

        point.setName(request.name());
        point.setAddress(request.address());
        point.setWorkingHours(request.workingHours());
        point.getAcceptedCategories().clear();
        point.getAcceptedCategories().addAll(request.acceptedCategories());

        return DestinationPointResponse.from(destinationPointRepository.save(point));
    }

    @Override
    @Transactional
    public void deleteDestinationPoint(UUID id) {
        DestinationPoint point =
                destinationPointRepository
                        .findById(id)
                        .orElseThrow(() -> new DestinationPointNotFoundException(id));

        access.requireFundOwner(point);
        if (deliveryRepository.existsByDestinationPointId(id)) {
            throw new DestinationPointInUseException(id);
        }

        destinationPointRepository.delete(point);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LotResponse> getReservedLots() {
        return lotRepository.findAllByStatusWithItems(LotStatus.RESERVED).stream()
                .filter(lot -> access.canRead(lot, null))
                .map(LotResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LotResponse getLotOverview(UUID lotId) {
        FoodLot lot =
                lotRepository.findByIdWithItems(lotId).orElseThrow(() -> new LotNotFoundException(lotId));
        access.require(access.canRead(lot, deliveryRepository.findByLotIdWithLot(lotId).orElse(null)));
        return LotResponse.from(lot);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeliveryResponse> getDeliveries() {
        List<Delivery> deliveries;
        if (access.hasRole(ROLE_ADMIN)) {
            deliveries = deliveryRepository.findAllWithLotAndPoint();
        } else if (access.profileId() == null) {
            deliveries = List.of();
        } else if (access.hasRole(ROLE_DONOR)) {
            deliveries = deliveryRepository.findAllByDonor(access.profileId());
        } else if (access.hasRole(ROLE_COORDINATOR)) {
            deliveries = deliveryRepository.findAllByFund(access.profileId());
        } else if (access.hasRole(ROLE_VOLUNTEER)) {
            deliveries = deliveryRepository.findAllByVolunteerIdWithLotAndPoint(access.profileId());
        } else {
            throw new ForbiddenActionException("Немає доступу до доставок");
        }
        return deliveries.stream().map(DeliveryResponse::from).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(UUID lotId) {
        Delivery delivery =
                deliveryRepository
                        .findByLotIdWithLot(lotId)
                        .orElseThrow(() -> new DeliveryNotFoundException(lotId));
        access.require(access.canRead(delivery.getLot(), delivery));
        return DeliveryResponse.from(delivery);
    }

    @Override
    @AuditAction(action = "PICKUP_LOT")
    @Transactional
    public DeliveryResponse pickup(UUID lotId, PickupRequest request) {
        FoodLot lot = lotRepository.findById(lotId).orElseThrow(() -> new LotNotFoundException(lotId));
        access.require(access.hasRole(ROLE_DONOR) && access.owns(lot.getDonorOrgId()));
        requireStatus(lot, LotStatus.RESERVED);
        Instant now = Instant.now(clock);
        if (lot.getReservedByVolunteerId() == null
                || lot.getReservedUntil() == null
                || !now.isBefore(lot.getReservedUntil())
                || lot.getPickupFrom() == null
                || lot.getPickupTo() == null
                || now.isBefore(lot.getPickupFrom())
                || !now.isBefore(lot.getPickupTo())) {
            throw new ConflictException("Передача дозволена лише у вікні самовивозу з чинним резервом");
        }
        if (lot.hasExpiredItemsAt(now)) {
            throw new BusinessRuleException("Строк придатності продуктів минув");
        }
        boolean latePickup = lot.getPickupTargetAt() != null && now.isAfter(lot.getPickupTargetAt());

        statusChanger.transition(lot, LotStatus.PICKED_UP, "Лот передано волонтеру");

        Delivery delivery =
                new Delivery(
                        UUID.randomUUID(),
                        lot,
                        lot.getReservedByVolunteerId(),
                        now,
                        request.actualWeightKg(),
                        latePickup);

        deliveryRepository.save(delivery);
        lotRepository.save(lot);
        publishMetrics(delivery);

        return DeliveryResponse.from(delivery);
    }

    @Override
    @AuditAction(action = "DELIVER_LOT")
    @Transactional
    public DeliveryResponse deliver(UUID lotId, DeliveryRequest request) {
        Delivery delivery =
                deliveryRepository
                        .findByLotIdWithLot(lotId)
                        .orElseThrow(() -> new DeliveryNotFoundException(lotId));
        access.require(access.hasRole(ROLE_VOLUNTEER) && access.owns(delivery.getVolunteerId()));
        FoodLot lot = delivery.getLot();
        requireStatus(lot, LotStatus.PICKED_UP);
        Instant now = Instant.now(clock);
        if (TransitTiming.isLate(delivery.getPickedUpAt(), now, transitTimeout)) {
            throw new ConflictException("Термін доставки минув");
        }
        if (lot.hasExpiredItemsAt(now)) {
            throw new BusinessRuleException("Строк придатності продуктів минув");
        }

        DestinationPoint point =
                destinationPointRepository
                        .findByIdWithCategories(request.destinationPointId())
                        .orElseThrow(() -> new DestinationPointNotFoundException(request.destinationPointId()));

        requireVerifiedFund(point.getOrganizationId());
        if (!point.getAcceptedCategories().contains(lot.getCategory())) {
            throw new CategoryNotAcceptedException(point.getId(), lot.getCategory());
        }

        statusChanger.transition(lot, LotStatus.DELIVERED, "Доставлено до пункту призначення");

        delivery.setDestinationPoint(point);
        delivery.setDeliveredAt(now);
        delivery.setConfirmationCode(generateConfirmationCode());

        deliveryRepository.save(delivery);
        lotRepository.save(lot);

        publishMetrics(delivery);
        return DeliveryResponse.from(delivery);
    }

    @Override
    @AuditAction(action = "CONFIRM_DELIVERY", logParameters = false)
    @Transactional(
            noRollbackFor = {
                    InvalidConfirmationCodeException.class,
                    ConfirmationAttemptsExceededException.class
            })
    public DeliveryResponse confirm(UUID lotId, ConfirmationRequest request) {
        Delivery delivery =
                deliveryRepository
                        .findByLotIdWithLot(lotId)
                        .orElseThrow(() -> new DeliveryNotFoundException(lotId));
        access.require(
                access.hasRole(ROLE_COORDINATOR)
                        && delivery.getDestinationPoint() != null
                        && access.owns(delivery.getDestinationPoint().getOrganizationId()));
        FoodLot lot = delivery.getLot();
        requireStatus(lot, LotStatus.DELIVERED);

        if (delivery.isConfirmationLocked()) {
            throw new ConfirmationAttemptsExceededException();
        }
        if (!request.confirmationCode().equals(delivery.getConfirmationCode())) {
            delivery.registerFailedConfirmationAttempt();
            deliveryRepository.save(delivery);
            log.warn("Невірний код підтвердження для лота {}", lotId);
            if (delivery.isConfirmationLocked()) {
                throw new ConfirmationAttemptsExceededException();
            }
            throw new InvalidConfirmationCodeException();
        }

        WeightToleranceStrategy strategy = weightToleranceStrategies.get(lot.getCategory());
        if (strategy == null) {
            throw new IllegalStateException(
                    "Немає стратегії допуску ваги для категорії " + lot.getCategory());
        }

        LotStatus nextStatus =
                hasWeightDifference(
                        delivery.getPickupWeightKg(),
                        request.receivedWeightKg(),
                        strategy.tolerancePercent())
                        ? LotStatus.DISPUTED
                        : LotStatus.CONFIRMED;

        statusChanger.transition(
                lot,
                nextStatus,
                nextStatus == LotStatus.CONFIRMED
                        ? "Отримання підтверджено"
                        : "Виявлено розбіжність у вазі");

        delivery.setConfirmedAt(Instant.now(clock));
        delivery.setReceivedWeightKg(request.receivedWeightKg());

        deliveryRepository.save(delivery);
        lotRepository.save(lot);

        publishMetrics(delivery);
        delivery.setConfirmationCode(null);
        DeliveryResponse response = DeliveryResponse.from(delivery);
        DeliveryOutcome outcome =
                nextStatus == LotStatus.CONFIRMED ? DeliveryOutcome.CONFIRMED : DeliveryOutcome.DISPUTED;

        eventPublisher.publishEvent(
                new DeliveryFinishedEvent(
                        lot.getId(),
                        lot.getDonorOrgId(),
                        delivery.getVolunteerId(),
                        outcome,
                        delivery.isLatePickup()));

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public ConfirmationCodeResponse getConfirmationCode(UUID lotId) {
        Delivery delivery =
                deliveryRepository
                        .findByLotIdWithLot(lotId)
                        .orElseThrow(() -> new DeliveryNotFoundException(lotId));
        access.require(access.hasRole(ROLE_VOLUNTEER) && access.owns(delivery.getVolunteerId()));
        requireStatus(delivery.getLot(), LotStatus.DELIVERED);
        if (delivery.isConfirmationLocked()) {
            throw new ConfirmationAttemptsExceededException();
        }
        return new ConfirmationCodeResponse(delivery.getConfirmationCode());
    }

    @Override
    @AuditAction(action = "RESET_CONFIRMATION_CODE")
    @Transactional
    public void resetConfirmationCode(UUID lotId) {
        access.require(access.hasRole(ROLE_ADMIN));
        Delivery delivery = deliveryRepository.findByLotIdWithLot(lotId)
                .orElseThrow(() -> new DeliveryNotFoundException(lotId));
        requireStatus(delivery.getLot(), LotStatus.DELIVERED);
        if (!delivery.isConfirmationLocked()) {
            throw new ConflictException("Код не заблоковано");
        }
        String replacement;
        do {
            replacement = generateConfirmationCode();
        } while (replacement.equals(delivery.getConfirmationCode()));
        delivery.resetConfirmationCode(replacement);
        deliveryRepository.save(delivery);
    }

    @Override
    @Transactional
    public int failStaleDeliveries() {
        Instant before = Instant.now(clock).minus(transitTimeout);
        List<Delivery> stale = deliveryRepository.findStaleByLotStatus(LotStatus.PICKED_UP, before);
        List<FoodLot> lots = stale.stream().map(Delivery::getLot).toList();
        for (Delivery delivery : stale) {
            statusChanger.transition(delivery.getLot(), LotStatus.FAILED, "Термін доставки минув");
            delivery.setFailedAt(Instant.now(clock));
            publishMetrics(delivery);
        }
        deliveryRepository.saveAll(stale);
        lotRepository.saveAll(lots);
        return lots.size();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> getHistory(UUID lotId) {
        FoodLot lot = lotRepository.findById(lotId).orElseThrow(() -> new LotNotFoundException(lotId));
        access.require(access.canRead(lot, deliveryRepository.findByLotIdWithLot(lotId).orElse(null)));

        return historyRecorder.findByLot(lotId).stream().map(this::toHistoryResponse).toList();
    }

    private StatusHistoryResponse toHistoryResponse(LotStatusHistoryEntry history) {
        return new StatusHistoryResponse(
                history.fromStatus(),
                history.toStatus(),
                history.changedAt(),
                history.comment(),
                history.changedByUserId());
    }

    private boolean hasWeightDifference(
            BigDecimal pickupWeight, BigDecimal receivedWeight, BigDecimal tolerancePercent) {
        BigDecimal differenceTimesHundred =
                receivedWeight.subtract(pickupWeight).abs().multiply(ONE_HUNDRED);
        BigDecimal allowedDifferenceTimesHundred = pickupWeight.multiply(tolerancePercent);
        return differenceTimesHundred.compareTo(allowedDifferenceTimesHundred) > 0;
    }

    private void requireVerifiedFund(UUID organizationId) {
        OrganizationAccess port = organizations.getIfAvailable();
        if (port == null || !port.isVerifiedFund(organizationId)) {
            throw new BusinessRuleException(
                    "Фонд не верифіковано або сервіс організацій ще не підключено");
        }
    }

    private void requireStatus(FoodLot lot, LotStatus expected) {
        if (lot.getStatus() != expected) {
            throw new ConflictException("Операція недоступна для статусу " + lot.getStatus());
        }
    }

    private void publishMetrics(Delivery delivery) {
        FoodLot lot = delivery.getLot();
        eventPublisher.publishEvent(
                new DeliveryMetricsEvent(
                        UUID.randomUUID(),
                        lot.getId(),
                        lot.getDonorOrgId(),
                        delivery.getVolunteerId(),
                        delivery.getDestinationPoint() == null
                                ? null
                                : delivery.getDestinationPoint().getOrganizationId(),
                        lot.getStatus(),
                        lot.getTotalWeightKg(),
                        delivery.getPickupWeightKg(),
                        delivery.getReceivedWeightKg(),
                        delivery.getPickedUpAt(),
                        delivery.getDeliveredAt(),
                        delivery.getConfirmedAt(),
                        delivery.isLatePickup()));
    }

    private String generateConfirmationCode() {
        return "%06d".formatted(CODE_RANDOM.nextInt(1_000_000));
    }
}

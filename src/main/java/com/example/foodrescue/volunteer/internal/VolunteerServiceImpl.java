package com.example.foodrescue.volunteer.internal;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.DeliveryOutcome;
import com.example.foodrescue.delivery.DestinationPoint;
import com.example.foodrescue.delivery.DestinationPointRepository;
import com.example.foodrescue.delivery.DestinationPointResponse;
import com.example.foodrescue.volunteer.*;
import com.example.foodrescue.volunteer.internal.exception.DuplicateVolunteerException;
import com.example.foodrescue.volunteer.internal.exception.ReservationDeniedException;
import com.example.foodrescue.volunteer.internal.exception.VolunteerHasActiveLotsException;
import com.example.foodrescue.volunteer.internal.exception.VolunteerNotFoundException;
import com.example.foodrescue.volunteer.internal.strategy.ReservationAccessStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Validated
@Transactional(readOnly = true)
public class VolunteerServiceImpl implements VolunteerService {

    private static final Logger log = LoggerFactory.getLogger(VolunteerServiceImpl.class);
    private static final int RESERVE_DURATION_MINUTES = 30;
    private static final int PICKUP_TARGET_MINUTES = 15;

    private final VolunteerRepository volunteerRepository;
    private final LotRepository lotRepository;
    private final LotStatusChanger statusChanger;
    private final DestinationPointRepository destinationPointRepository;
    private final Map<VolunteerTier, ReservationAccessStrategy> accessStrategies = new EnumMap<>(VolunteerTier.class);
    private final Clock clock;
    private final CurrentUser currentUser;
    private final VolunteerIncidents incidents;
    private final OrganizationAccess organizationAccess;

    public VolunteerServiceImpl(VolunteerRepository volunteerRepository,
                                LotRepository lotRepository,
                                LotStatusChanger statusChanger,
                                DestinationPointRepository destinationPointRepository,
                                List<ReservationAccessStrategy> accessStrategies,
                                Clock clock,
                                CurrentUser currentUser,
                                VolunteerIncidents incidents, OrganizationAccess organizationAccess) {
        this.volunteerRepository = volunteerRepository;
        this.lotRepository = lotRepository;
        this.statusChanger = statusChanger;
        this.destinationPointRepository = destinationPointRepository;
        accessStrategies.forEach(strategy -> this.accessStrategies.put(strategy.tier(), strategy));
        this.clock = clock;
        this.currentUser = currentUser;
        this.incidents = incidents;
        this.organizationAccess = organizationAccess;
    }

    @Override
    @Transactional
    public VolunteerResponse create(VolunteerRequest request) {
        requireCoordinatorProfile();
        if (volunteerRepository.existsByEmail(request.email())) {
            throw new DuplicateVolunteerException(request.email());
        }

        VolunteerProfile profile = new VolunteerProfile(UUID.randomUUID());
        profile.setFullName(request.fullName());
        profile.setEmail(request.email());
        profile.setPhone(request.phone());
        profile.setTransportType(request.transportType());
        profile.setActivityZone(request.activityZone());
        VolunteerResponse response = VolunteerResponse.from(volunteerRepository.save(profile));
        if (log.isInfoEnabled()) {
            log.info("Зареєстровано волонтера {} з email {}", response.id(), SensitiveDataMasker.maskEmail(request.email()));
        }
        return response;
    }

    @Override
    public VolunteerResponse getById(UUID id) {
        requireProfileAccess(id);
        log.debug("Завантаження волонтера {}", id);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(id)
                .orElseThrow(() -> new VolunteerNotFoundException(id));
        return VolunteerResponse.from(profile);
    }

    @Override
    public List<VolunteerResponse> getAll() {
        requireCoordinatorProfile();
        return volunteerRepository.findAllWithPoints().stream()
                .map(VolunteerResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public VolunteerResponse update(UUID id, VolunteerRequest request) {
        requireProfileAccess(id);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(id)
                .orElseThrow(() -> new VolunteerNotFoundException(id));

        if (volunteerRepository.existsByEmailAndIdNot(request.email(), id)) {
            throw new DuplicateVolunteerException(request.email());
        }

        profile.setFullName(request.fullName());
        profile.setEmail(request.email());
        profile.setPhone(request.phone());
        profile.setTransportType(request.transportType());
        profile.setActivityZone(request.activityZone());
        VolunteerResponse response = VolunteerResponse.from(volunteerRepository.save(profile));
        log.info("Оновлено профіль волонтера {}", response.id());
        return response;
    }

    @Override
    public VolunteerResponse getOwnProfile() {
        return getById(currentVolunteerId());
    }

    @Override
    @Transactional
    public VolunteerResponse updateSettings(UUID id, VolunteerSettings settings) {
        requireProfileAccess(id);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(id)
                .orElseThrow(() -> new VolunteerNotFoundException(id));
        profile.setTransportType(settings.transportType());
        profile.setActivityZone(settings.activityZone());
        profile.setSearchArea(settings.centerLatitude(), settings.centerLongitude(), settings.radiusKm());
        return VolunteerResponse.from(profile);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        requireCoordinatorProfile();
        VolunteerProfile profile = volunteerRepository.findForUpdate(id)
                .orElseThrow(() -> new VolunteerNotFoundException(id));

        boolean hasActiveLots = lotRepository.existsByReservedByVolunteerIdAndStatusIn(
                id, EnumSet.of(LotStatus.RESERVED, LotStatus.PICKED_UP, LotStatus.DELIVERED));
        if (hasActiveLots) {
            throw new VolunteerHasActiveLotsException(id);
        }

        volunteerRepository.delete(profile);
        log.info("Видалено волонтера {}", id);
    }

    @Override
    @AuditAction(action = "RESERVE_LOT")
    @Transactional
    public void reserve(UUID lotId) {
        UUID volunteerId = currentVolunteerId();
        FoodLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new LotNotFoundException(lotId));
        if (lot.getStatus() != LotStatus.PUBLISHED) {
            throw new InvalidLotStateException("Зарезервувати можна лише опублікований лот");
        }
        VolunteerProfile volunteer = volunteerRepository.findForUpdate(volunteerId)
                .orElseThrow(() -> new VolunteerNotFoundException(volunteerId));
        Instant now = Instant.now(clock);

        if (hasActiveReservation(volunteerId)) {
            throw new ReservationDeniedException("Спочатку завершіть або скасуйте поточне резервування");
        }
        if (!canReserve(volunteer, lot, now) || !isEligibleDestination(lot, findAssignedPoint(lot))) {
            if (volunteer.isSuspendedAt(now)) {
                throw new ReservationDeniedException("Нові резервування призупинено до "
                        + volunteer.getSuspendedUntil());
            }
            throw new ReservationDeniedException(
                    "Лот недоступний для резервування зараз або для вашого рівня доступу");
        }

        Instant start = now.isAfter(lot.getPickupFrom()) ? now : lot.getPickupFrom();
        Instant deadline = start.plus(RESERVE_DURATION_MINUTES, ChronoUnit.MINUTES);
        lot.setReservedByVolunteerId(volunteerId);
        lot.setReservedUntil(deadline.isBefore(lot.getPickupTo()) ? deadline : lot.getPickupTo());
        Instant target = start.plus(PICKUP_TARGET_MINUTES, ChronoUnit.MINUTES);
        lot.setPickupTargetAt(target.isBefore(lot.getReservedUntil()) ? target : lot.getReservedUntil());
        statusChanger.transition(lot, LotStatus.RESERVED, "Зарезервовано");
        lotRepository.saveAndFlush(lot);
        log.info("Волонтер {} зарезервував лот {}", volunteerId, lotId);
    }

    @Override
    @AuditAction(action = "CANCEL_RESERVATION")
    @Transactional
    public void cancelReservation(UUID lotId) {
        FoodLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new LotNotFoundException(lotId));
        if (lot.getStatus() != LotStatus.RESERVED) {
            throw new InvalidLotStateException("Лот " + lotId + " не зарезервовано, скасовувати нічого");
        }
        if (!currentVolunteerId().equals(lot.getReservedByVolunteerId())) {
            throw new ForbiddenActionException("Лот зарезервовано іншим волонтером");
        }

        Instant now = Instant.now(clock);
        if (lot.getReservedUntil() != null && !now.isBefore(lot.getReservedUntil())) {
            throw new InvalidLotStateException("Термін резервування вже минув");
        }
        release(lot, now, "Резерв скасовано");
        lotRepository.save(lot);
        log.info("Резерв скасовано на лоті {}", lotId);
    }

    @Override
    @Transactional
    public int releaseOverdueReservations() {
        Instant now = Instant.now(clock);
        List<FoodLot> overdue = lotRepository.findByStatusAndReservedUntilBefore(
                        LotStatus.RESERVED, now).stream()
                .sorted(Comparator.comparing(FoodLot::getReservedByVolunteerId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        for (FoodLot lot : overdue) {
            if (isEligibleDestination(lot, findAssignedPoint(lot))) {
                incidents.recordExpiredReservation(lot, now);
            }
            release(lot, now, "Термін резервування минув");
        }
        lotRepository.saveAll(overdue);
        return overdue.size();
    }

    @Override
    public List<LotResponse> getAvailableLots() {
        return searchAvailableLots().stream().map(AvailableLotResponse::lot).toList();
    }

    @Override
    public List<AvailableLotResponse> searchAvailableLots() {
        UUID volunteerId = currentVolunteerId();
        VolunteerProfile volunteer = volunteerRepository.findById(volunteerId)
                .orElseThrow(() -> new VolunteerNotFoundException(volunteerId));
        Instant now = Instant.now(clock);
        if (hasActiveReservation(volunteerId)) {
            return List.of();
        }
        boolean filterByDistance = volunteer.getRadiusKm() != null
                && volunteer.getCenterLatitude() != null && volunteer.getCenterLongitude() != null;
        Map<UUID, DestinationPoint> points = destinationPointRepository.findAllWithCategories().stream()
                .collect(Collectors.toMap(DestinationPoint::getId, Function.identity()));
        return lotRepository.findAllByStatusWithItems(LotStatus.PUBLISHED).stream()
                .filter(lot -> canReserve(volunteer, lot, now))
                .filter(lot -> lot.getDestinationPointId() != null
                        && isEligibleDestination(lot, points.get(lot.getDestinationPointId())))
                .filter(lot -> !filterByDistance
                        || (lot.getPickupLatitude() != null && lot.getPickupLongitude() != null))
                .map(lot -> new AvailableLotResponse(LotResponse.from(lot),
                        filterByDistance ? distanceKm(volunteer, lot) : null,
                        DestinationPointResponse.from(points.get(lot.getDestinationPointId()))))
                .filter(result -> !filterByDistance || result.distanceKm() <= volunteer.getRadiusKm())
                .sorted(Comparator.comparing(AvailableLotResponse::distanceKm,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    public List<LotResponse> getReservations() {
        UUID volunteerId = currentVolunteerId();
        Instant now = Instant.now(clock);
        return lotRepository.findAllByStatusWithItems(LotStatus.RESERVED).stream()
                .filter(lot -> volunteerId.equals(lot.getReservedByVolunteerId()))
                .filter(lot -> lot.getReservedUntil() == null || now.isBefore(lot.getReservedUntil()))
                .map(LotResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public void recordOutcome(UUID volunteerId, DeliveryOutcome outcome, boolean latePickup) {
        if (!volunteerRepository.existsById(volunteerId)) {
            throw new VolunteerNotFoundException(volunteerId);
        }

        switch (outcome) {
            case CONFIRMED -> volunteerRepository.incrementCompleted(volunteerId);
            case DISPUTED -> volunteerRepository.incrementDisputed(volunteerId);
        }

        if (latePickup) {
            volunteerRepository.incrementLatePickups(volunteerId);
        }
        log.info("Записано результат {} для волонтера {}, запізнення: {}", outcome, volunteerId, latePickup);
    }

    @Override
    @Transactional
    public PreferredPointResponse addPreferredPoint(UUID volunteerId, UUID pointId) {
        requireProfileAccess(volunteerId);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(volunteerId)
                .orElseThrow(() -> new VolunteerNotFoundException(volunteerId));
        DestinationPoint point = destinationPointRepository.findById(pointId)
                .orElseThrow(() -> new NotFoundException(
                        "Точку призначення " + pointId + " не знайдено"));

        profile.getPreferredPoints().add(point);
        volunteerRepository.save(profile);
        log.debug("Волонтер {} додав бажану точку {}", volunteerId, pointId);
        return new PreferredPointResponse(point.getId(), point.getName());
    }

    @Override
    @Transactional
    public void removePreferredPoint(UUID volunteerId, UUID pointId) {
        requireProfileAccess(volunteerId);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(volunteerId)
                .orElseThrow(() -> new VolunteerNotFoundException(volunteerId));

        boolean removed = profile.getPreferredPoints().removeIf(p -> p.getId().equals(pointId));
        if (!removed) {
            throw new NotFoundException(
                    "Точку " + pointId + " не знайдено у бажаних точках волонтера " + volunteerId);
        }

        volunteerRepository.save(profile);
        log.debug("Волонтер {} видалив бажану точку {}", volunteerId, pointId);
    }

    @Override
    public List<PreferredPointResponse> getPreferredPoints(UUID volunteerId) {
        requireProfileAccess(volunteerId);
        VolunteerProfile profile = volunteerRepository.findByIdWithPoints(volunteerId)
                .orElseThrow(() -> new VolunteerNotFoundException(volunteerId));
        return profile.getPreferredPoints().stream()
                .map(p -> new PreferredPointResponse(p.getId(), p.getName()))
                .toList();
    }

    private UUID currentVolunteerId() {
        UUID profileId = currentUser.profileId();
        if (profileId == null) {
            throw new ForbiddenActionException("Користувач не пов'язаний з профілем волонтера");
        }
        return profileId;
    }

    private void requireProfileAccess(UUID id) {
        requireCoordinatorProfile();
        if (!currentUser.hasRole("ADMIN") && !currentUser.hasRole("COORDINATOR")
                && !id.equals(currentUser.profileId())) {
            throw new ForbiddenActionException("Цей профіль доступний лише його власнику або адміністратору чи координатору");
        }
    }

    private void requireCoordinatorProfile() {
        if (currentUser.hasRole("COORDINATOR") && !currentUser.hasRole("ADMIN")
                && currentUser.profileId() == null) {
            throw new ForbiddenActionException("Акаунт координатора не прив’язано до фонду");
        }
    }

    private boolean hasActiveReservation(UUID volunteerId) {
        return lotRepository.existsByReservedByVolunteerIdAndStatusIn(
                volunteerId, EnumSet.of(LotStatus.RESERVED));
    }

    private boolean canReserve(VolunteerProfile volunteer, FoodLot lot, Instant now) {
        return lot.getStatus() == LotStatus.PUBLISHED && !volunteer.isSuspendedAt(now)
                && lot.getPickupFrom() != null && lot.getPickupTo() != null
                && now.isBefore(lot.getPickupTo())
                && !now.isBefore(lot.getPickupFrom().minus(RESERVE_DURATION_MINUTES, ChronoUnit.MINUTES))
                && !lot.hasExpiredItemsAt(lot.getPickupTo())
                && accessStrategies.get(volunteer.getTier()).canReserve(lot, now)
                && organizationAccess.isVerifiedDonor(lot.getDonorOrgId());
    }

    private DestinationPoint findAssignedPoint(FoodLot lot) {
        return lot.getDestinationPointId() == null ? null : destinationPointRepository
                .findByIdWithCategories(lot.getDestinationPointId()).orElse(null);
    }

    private boolean isEligibleDestination(FoodLot lot, DestinationPoint point) {
        return point != null && point.getAcceptedCategories().contains(lot.getCategory())
                && organizationAccess.isVerifiedFund(point.getOrganizationId());
    }

    private void release(FoodLot lot, Instant now, String reason) {
        statusChanger.transition(lot, LotStatus.PUBLISHED, reason);
        lot.clearReservation();
        if (lot.getPickupTo() != null && !now.isBefore(lot.getPickupTo())) {
            statusChanger.transition(lot, LotStatus.EXPIRED, "Вікно самовивозу завершилося");
        }
    }

    private static double distanceKm(VolunteerProfile volunteer, FoodLot lot) {
        double centerLatitude = Math.toRadians(volunteer.getCenterLatitude());
        double lotLatitude = Math.toRadians(lot.getPickupLatitude());
        double latitudeDelta = lotLatitude - centerLatitude;
        double longitudeDelta = Math.toRadians(lot.getPickupLongitude() - volunteer.getCenterLongitude());
        double latitudeTerm = Math.sin(latitudeDelta / 2);
        double longitudeTerm = Math.sin(longitudeDelta / 2);
        double haversine = latitudeTerm * latitudeTerm
                + Math.cos(centerLatitude) * Math.cos(lotLatitude) * longitudeTerm * longitudeTerm;
        return 2 * 6371.0088 * Math.asin(Math.sqrt(Math.clamp(haversine, 0, 1)));
    }
}

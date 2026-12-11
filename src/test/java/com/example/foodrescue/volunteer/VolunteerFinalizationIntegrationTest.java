package com.example.foodrescue.volunteer;

import com.example.foodrescue.StubChatModelConfiguration;
import com.example.foodrescue.TestPrincipals;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.DeliveryFinishedEvent;
import com.example.foodrescue.delivery.DeliveryOutcome;
import com.example.foodrescue.security.user.AppRole;
import com.example.foodrescue.security.user.AppUser;
import com.example.foodrescue.security.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "foodrescue.scheduling.enabled=false",
        "security.jwt.secret=volunteer-integration-fixture-at-least-32-bytes",
        "spring.datasource.url=jdbc:h2:mem:volunteer-final;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.jpa.show-sql=false",
        "spring.task.execution.pool.core-size=1",
        "spring.task.execution.pool.max-size=1"
})
@AutoConfigureMockMvc
@Import({StubChatModelConfiguration.class, VolunteerFinalizationIntegrationTest.ClockConfiguration.class})
class VolunteerFinalizationIntegrationTest {
    private static final Instant UTC_MONTH_END = Instant.parse("2030-08-31T23:59:00Z");
    private static final String PASSWORD = "fixture-volunteer-password";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder encoder;
    @Autowired
    LotRepository lots;
    @Autowired
    ReleaseOverdueReservationsJob expirationJob;
    @Autowired
    ApplicationEventPublisher events;
    @Autowired
    TransactionTemplate transactions;
    @Autowired
    MutableClock clock;
    @Autowired
    @Qualifier("applicationTaskExecutor")
    AsyncTaskExecutor eventExecutor;

    private AppUser volunteer;
    private AppUser otherVolunteer;
    private AppUser donor;
    private AppUser coordinator;

    @BeforeEach
    void prepare() {
        clock.now = UTC_MONTH_END;
        volunteer = volunteer();
        otherVolunteer = volunteer();
        donor = account(AppRole.DONOR);
        TestOrganizations.put(jdbc, donor.getProfileId(), "DONOR", true);
        coordinator = account(AppRole.COORDINATOR);
    }

    @Test
    void reservationIsPrivateAndTheDeadlineStartsAtPickupOpening() throws Exception {
        FoodLot lot = published(FoodCategory.BAKERY, 5, clock.instant().plusSeconds(1800),
                clock.instant().plusSeconds(2400));
        mvc.perform(post("/api/v1/lots/{id}/reservation", lot.getId()).with(user(volunteer)))
                .andExpect(status().isCreated());
        assertThat(lots.findById(lot.getId()).orElseThrow().getReservedUntil()).isEqualTo(lot.getPickupTo());
        awaitEventDelivery();
        assertThat(jdbc.sql("select lot_id from notifications where user_id = ?")
                .param(volunteer.getId()).query(UUID.class).single()).isEqualTo(lot.getId());
        mvc.perform(get("/api/v1/notifications").with(user(volunteer)))
                .andExpect(jsonPath("$[0].lotId").value(lot.getId().toString()));
        mvc.perform(get("/notifications").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(notificationLink("/deliveries/", lot.getId()));
        mvc.perform(get("/notifications").with(user(donor)))
                .andExpect(status().isOk())
                .andExpect(notificationLink("/lots/", lot.getId()));

        mvc.perform(get("/reservations").with(user(volunteer)))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(lot.getTitle())));
        mvc.perform(get("/reservations").with(user(otherVolunteer)))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString(lot.getTitle()))));
        mvc.perform(post("/reservations/{id}/cancel", lot.getId()).with(user(otherVolunteer)).with(csrf()))
                .andExpect(redirectedUrl("/reservations"));
        assertThat(lots.findById(lot.getId()).orElseThrow().getReservedByVolunteerId()).isEqualTo(volunteer.getProfileId());
        mvc.perform(post("/reservations/{id}/cancel", lot.getId()).with(user(volunteer)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/reservations/{id}/cancel", lot.getId()).with(user(volunteer)).with(csrf()))
                .andExpect(redirectedUrl("/reservations"));
        assertThat(lots.findById(lot.getId()).orElseThrow().getStatus()).isEqualTo(LotStatus.PUBLISHED);
        assertThat(incidentCount("volunteer_incidents")).isZero();
        awaitEventDelivery();
        mvc.perform(get("/notifications").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/deliveries/" + lot.getId() + "\""))))
                .andExpect(content().string(containsString("Резерв знято · лот " + lot.getId())));
    }

    @Test
    void coordinatorNotificationLinksToDeliveryAtOwnFund() throws Exception {
        AppUser fundCoordinator = users.findByUsername("coordinator1").orElseThrow();
        FoodLot lot = readyLot();
        UUID lotId = lot.getId();
        UUID point = lot.getDestinationPointId();
        assertThat(jdbc.sql("select organization_id from destination_points where id = ?")
                .param(point).query(UUID.class).single()).isEqualTo(fundCoordinator.getProfileId());

        mvc.perform(post("/api/v1/lots/{id}/reservation", lotId).with(user(volunteer)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/lots/{id}/pickup", lotId).with(user(donor))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"actualWeightKg\":5}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/lots/{id}/delivery", lotId).with(user(volunteer))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"destinationPointId\":\"" + point + "\"}"))
                .andExpect(status().isOk());
        awaitEventDelivery();

        mvc.perform(get("/notifications").with(user(fundCoordinator)))
                .andExpect(status().isOk())
                .andExpect(notificationLink("/deliveries/", lotId));
        mvc.perform(get("/notifications").with(user(coordinator)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("href=\"/deliveries/" + lotId + "\""))));
    }

    @Test
    void legacyNotificationCanLinkAndNotificationWithoutLotCanBeRead() throws Exception {
        UUID lotId = readyLot().getId();
        UUID legacy = insertNotificationWithoutStoredLotId(donor.getId(), "Лот зарезервовано · лот " + lotId);
        UUID general = insertNotificationWithoutStoredLotId(donor.getId(), "Сповіщення для акаунта");
        UUID malformed = insertNotificationWithoutStoredLotId(donor.getId(), "Загальне оновлення · лот " + lotId + " (архів)");

        mvc.perform(get("/api/v1/notifications").with(user(donor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].lotId", legacy).value(org.hamcrest.Matchers.contains(lotId.toString())))
                .andExpect(jsonPath("$[?(@.id == '%s')].lotId", general).isEmpty())
                .andExpect(jsonPath("$[?(@.id == '%s')].lotId", malformed).isEmpty());
        mvc.perform(get("/notifications").with(user(donor)))
                .andExpect(status().isOk())
                .andExpect(notificationLink("/lots/", lotId))
                .andExpect(content().string(containsString("Загальне оновлення · лот " + lotId + " (архів)")))
                .andExpect(content().string(containsString("Сповіщення для акаунта")));
        mvc.perform(post("/notifications/{id}/read", general).with(user(donor)).with(csrf()).param("unread", "true"))
                .andExpect(redirectedUrl("/notifications?unread=true"));
        mvc.perform(get("/notifications").with(user(donor)).param("unread", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Сповіщення для акаунта"))));
    }

    @Test
    void concurrentRequestsLeaveOneReservationAndOneReserveNotification() throws Exception {
        FoodLot lot = readyLot();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> reserveAfter(start, lot, volunteer));
            var second = executor.submit(() -> reserveAfter(start, lot, otherVolunteer));
            start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        UUID winner = lots.findById(lot.getId()).orElseThrow().getReservedByVolunteerId();
        AppUser owner = winner.equals(volunteer.getProfileId()) ? volunteer : otherVolunteer;
        await().untilAsserted(() -> assertThat(jdbc.sql(
                "select count(*) from notifications where user_id = ?").param(owner.getId()).query(Long.class).single())
                .isEqualTo(1));
    }

    @Test
    void geoSearchUsesSameTimeAndTierRulesAsReservation() throws Exception {
        mvc.perform(post("/volunteer/profile").with(user(volunteer)).with(csrf())
                        .param("transportType", "BIKE").param("activityZone", "Київ")
                        .param("centerLatitude", "50.45").param("centerLongitude", "30.52").param("radiusKm", "5"))
                .andExpect(redirectedUrl("/volunteer/profile"));
        FoodLot near = located(50.45, 30.53);
        FoodLot next = located(50.47, 30.52);
        FoodLot far = located(51.45, 30.52);
        FoodLot noCoordinates = readyLot();
        FoodLot tooEarly = published(FoodCategory.BAKERY, 5, clock.instant().plusSeconds(1801),
                clock.instant().plusSeconds(7200));
        FoodLot ended = published(FoodCategory.BAKERY, 5, clock.instant().minusSeconds(3600), clock.instant());
        FoodLot large = published(FoodCategory.BAKERY, 25, clock.instant(), clock.instant().plusSeconds(6000));
        jdbc.sql("update volunteers set completed_deliveries = 8, no_shows = 1 where id = ?")
                .param(volunteer.getProfileId()).update();

        mvc.perform(get("/api/v1/lots").param("view", "available").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].lot.id").value(org.hamcrest.Matchers.contains(
                        near.getId().toString(), next.getId().toString())))
                .andExpect(jsonPath("$[0].distanceKm").isNumber());
        mvc.perform(get("/api/v1/lots").param("view", "available").with(user(otherVolunteer)))
                .andExpect(jsonPath("$[*].lot.id").value(org.hamcrest.Matchers.hasItems(
                        near.getId().toString(), far.getId().toString(), noCoordinates.getId().toString())));
        for (FoodLot unavailable : List.of(tooEarly, ended, large, far, noCoordinates)) {
            mvc.perform(post("/api/v1/lots/{id}/reservation", unavailable.getId()).with(user(volunteer)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(put("/api/v1/volunteers/{id}/settings", volunteer.getProfileId()).with(user(volunteer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transportType":"BIKE","activityZone":"Київ","centerLatitude":91,"radiusKm":5}
                                """))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.searchAreaValid").exists());
        mvc.perform(get("/reservations").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(near.getId().toString())))
                .andExpect(content().string(not(containsString(far.getId().toString()))));
        mvc.perform(post("/api/v1/lots/{id}/reservation", near.getId()).with(user(volunteer)))
                .andExpect(status().isCreated());
        mvc.perform(get("/volunteer/profile").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Радіус")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Стандартний")));
        mvc.perform(get("/api/v1/volunteers/{id}", volunteer.getProfileId()).with(user(volunteer)))
                .andExpect(jsonPath("$.tier").value("STANDARD"));
        mvc.perform(get("/api/v1/volunteers/{id}", volunteer.getProfileId()).with(user(otherVolunteer)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/lots'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/notifications'].get").exists());
    }

    @Test
    void thirdDistinctExpiryInUtcMonthSuspendsNewReservationsAndFeedsReports() throws Exception {
        FoodLot repeated = readyLot();
        expire(repeated, false);
        clock.now = UTC_MONTH_END.plusSeconds(120);
        reserveAndExpire(repeated);
        reserveAndExpire(readyLot());
        assertThat(suspendedUntil()).isNull();
        FoodLot ended = readyLot();
        expire(ended, true);
        Instant endOfSuspension = clock.instant().plus(Duration.ofDays(7));
        assertThat(suspendedUntil()).isEqualTo(endOfSuspension);
        runExpiration();
        assertThat(suspendedUntil()).isEqualTo(endOfSuspension);
        assertThat(incidentCount("volunteer_incidents")).isEqualTo(4);
        await().untilAsserted(() -> assertThat(incidentCount("delivery_reservation_incidents")).isEqualTo(4));
        assertThat(lots.findById(ended.getId()).orElseThrow().getStatus()).isEqualTo(LotStatus.EXPIRED);
        await().untilAsserted(() -> mvc.perform(get("/api/v1/notifications").with(user(volunteer)))
                .andExpect(jsonPath("$[*].payload").value(org.hamcrest.Matchers.hasItem(
                        "Резерв знято · лот " + ended.getId())))
                .andExpect(jsonPath("$[*].payload").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(
                        "Лот опубліковано · лот " + ended.getId())))));

        mvc.perform(post("/api/v1/lots/{id}/reservation", readyLot().getId()).with(user(volunteer)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/volunteer/profile").with(user(volunteer))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Резервування призупинено")));
        mvc.perform(formLogin("/login").user(volunteer.getUsername()).password(PASSWORD))
                .andExpect(redirectedUrl("/reservations"));
        clock.now = endOfSuspension;
        mvc.perform(post("/api/v1/lots/{id}/reservation", readyLot().getId()).with(user(volunteer)))
                .andExpect(status().isCreated());
    }

    @Test
    void coordinatorWithoutFundCannotReadOrManageVolunteerProfiles() throws Exception {
        var coordinatorWithoutFund = TestPrincipals.coordinator(null);
        UUID profile = volunteer.getProfileId();
        mvc.perform(get("/api/v1/volunteers").with(coordinatorWithoutFund)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/volunteers/{id}", profile).with(coordinatorWithoutFund))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/volunteers/{id}/settings", profile).with(coordinatorWithoutFund)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transportType":"BIKE","activityZone":"Київ"}
                                """))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/volunteers/{id}/preferred-points", profile).with(coordinatorWithoutFund))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/volunteers/{id}", profile).with(coordinatorWithoutFund))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanSeeAndCancelLegacyReservationWithoutDeadline() throws Exception {
        FoodLot lot = readyLot();
        lot.setStatus(LotStatus.RESERVED);
        lot.setReservedByVolunteerId(volunteer.getProfileId());
        lots.save(lot);

        mvc.perform(get("/reservations").with(user(volunteer)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Без дедлайну")));
        mvc.perform(delete("/api/v1/lots/{id}/reservation", lot.getId()).with(user(otherVolunteer)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/lots/{id}/reservation", lot.getId()).with(user(volunteer)))
                .andExpect(status().isNoContent());
        FoodLot released = lots.findById(lot.getId()).orElseThrow();
        assertThat(released.getStatus()).isEqualTo(LotStatus.PUBLISHED);
        assertThat(released.getReservedByVolunteerId()).isNull();
        assertThat(incidentCount("volunteer_incidents")).isZero();
    }

    @Test
    void delayedJobCountsIncidentByDeadlineAndStartsSuspensionAtProcessingTime() {
        expire(readyLot(), false);
        expire(readyLot(), false);
        FoodLot third = readyLot();
        Instant deadline = Instant.parse("2030-08-31T23:59:59Z");
        third.setStatus(LotStatus.RESERVED);
        third.setReservedByVolunteerId(volunteer.getProfileId());
        third.setReservedUntil(deadline);
        lots.save(third);
        assertThat(suspendedUntil()).isNull();

        clock.now = Instant.parse("2030-09-01T00:00:10Z");
        runExpiration();

        assertThat(suspendedUntil()).isEqualTo(clock.instant().plus(Duration.ofDays(7)));
        await().untilAsserted(() -> assertThat(jdbc.sql("""
                select occurred_at from delivery_reservation_incidents where lot_id = ?
                """).param(third.getId()).query(OffsetDateTime.class).single().toInstant())
                .isEqualTo(deadline));
    }

    @Test
    void oldReservationsThatEndBeforeOrAtPickupOpeningAreReleasedWithoutPenalty() throws Exception {
        expire(readyLot(), false);
        expire(readyLot(), false);

        Instant pickupTo = clock.instant().plusSeconds(3600);
        FoodLot beforeOpening = published(FoodCategory.BAKERY, 5, clock.instant().plusSeconds(300), pickupTo);
        FoodLot atOpening = published(FoodCategory.BAKERY, 5, clock.instant().minusSeconds(1), pickupTo);
        expire(beforeOpening, false);
        expire(atOpening, false);
        awaitEventDelivery();

        for (FoodLot lot : List.of(beforeOpening, atOpening)) {
            FoodLot released = lots.findById(lot.getId()).orElseThrow();
            assertThat(released.getStatus()).isEqualTo(LotStatus.PUBLISHED);
            assertThat(released.getReservedByVolunteerId()).isNull();
            assertThat(released.getReservedUntil()).isNull();
        }
        assertThat(incidentCount("volunteer_incidents")).isEqualTo(2);
        assertThat(incidentCount("delivery_reservation_incidents")).isEqualTo(2);
        assertThat(suspendedUntil()).isNull();
        mvc.perform(get("/api/v1/volunteers/{id}", volunteer.getProfileId()).with(user(volunteer)))
                .andExpect(jsonPath("$.noShows").value(2));
        mvc.perform(post("/api/v1/lots/{id}/reservation", atOpening.getId()).with(user(volunteer)))
                .andExpect(status().isCreated());
    }

    @Test
    void donorReceivesModerationRejectionNotification() throws Exception {
        UUID lotId = UUID.randomUUID();
        LotStatusChangedEvent draft = new LotStatusChangedEvent(UUID.randomUUID(), lotId, donor.getProfileId(),
                null, null, LotStatus.DRAFT, donor.getId(), clock.instant());
        LotStatusChangedEvent rejected = new LotStatusChangedEvent(UUID.randomUUID(), lotId, donor.getProfileId(),
                null, LotStatus.PENDING_MODERATION, LotStatus.DRAFT, null, clock.instant());
        transactions.executeWithoutResult(transaction -> {
            events.publishEvent(draft);
            events.publishEvent(rejected);
        });

        await().untilAsserted(() -> mvc.perform(get("/api/v1/notifications").with(user(donor)))
                .andExpect(jsonPath("$[*].payload").value(org.hamcrest.Matchers.contains(
                        "Лот не пройшов модерацію · лот " + lotId))));
    }

    @Test
    void eventsUpdateRatingAndSendPrivateNotificationsOnce() throws Exception {
        UUID firstLot = UUID.randomUUID();
        LotStatusChangedEvent reserved = new LotStatusChangedEvent(UUID.randomUUID(), firstLot, donor.getProfileId(),
                volunteer.getProfileId(), LotStatus.PUBLISHED, LotStatus.RESERVED, volunteer.getId(), clock.instant());
        DeliveryMetricsEvent onTime = transit(firstLot, LotStatus.DELIVERED, 6);
        DeliveryMetricsEvent late = transit(UUID.randomUUID(), LotStatus.DELIVERED, 7);
        DeliveryMetricsEvent failed = transit(UUID.randomUUID(), LotStatus.FAILED, 0);
        DeliveryFinishedEvent finished = new DeliveryFinishedEvent(firstLot, donor.getProfileId(),
                volunteer.getProfileId(), DeliveryOutcome.CONFIRMED, false);
        transactions.executeWithoutResult(transaction -> {
            for (Object event : List.of(reserved, onTime, late, failed, finished)) {
                events.publishEvent(event);
            }
            events.publishEvent(reserved);
        });
        await().untilAsserted(() -> mvc.perform(get("/api/v1/volunteers/{id}", volunteer.getProfileId()).with(user(volunteer)))
                .andExpect(jsonPath("$.onTimeTransitCount").value(1))
                .andExpect(jsonPath("$.lateTransitCount").value(1))
                .andExpect(jsonPath("$.failedTransitCount").value(1))
                .andExpect(jsonPath("$.completedDeliveries").value(1))
                .andExpect(jsonPath("$.responsibilityScore").value(91)));
        await().untilAsserted(() -> assertThat(jdbc.sql("select count(*) from notifications where event_id = ?")
                .param(reserved.eventId()).query(Long.class).single()).isEqualTo(2));
        UUID notificationId = jdbc.sql("select id from notifications where user_id = ? and event_id = ?")
                .param(volunteer.getId()).param(reserved.eventId()).query(UUID.class).single();
        mvc.perform(post("/api/v1/notifications/{id}/read", notificationId).with(user(otherVolunteer)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notifications").with(user(otherVolunteer))).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/notifications").with(user(volunteer))).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Лот зарезервовано")));
        mvc.perform(post("/notifications/{id}/read", notificationId).with(user(volunteer)).with(csrf()))
                .andExpect(redirectedUrl("/notifications"));
        mvc.perform(get("/api/v1/notifications").param("unread", "true").with(user(volunteer)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/notifications").with(user(volunteer)))
                .andExpect(jsonPath("$[0].read").value(true));
        await().untilAsserted(() -> mvc.perform(get("/api/v1/notifications").with(user(coordinator)))
                .andExpect(jsonPath("$.length()").value(3)));
        transactions.executeWithoutResult(transaction -> events.publishEvent(onTime));
        awaitEventDelivery();
        mvc.perform(get("/api/v1/volunteers/{id}", volunteer.getProfileId()).with(user(volunteer)))
                .andExpect(jsonPath("$.onTimeTransitCount").value(1))
                .andExpect(jsonPath("$.responsibilityScore").value(91));
        mvc.perform(get("/api/v1/notifications").with(user(coordinator)))
                .andExpect(jsonPath("$.length()").value(3));
        mvc.perform(formLogin("/login").user(coordinator.getUsername()).password(PASSWORD))
                .andExpect(redirectedUrl("/deliveries"));
        mvc.perform(formLogin("/login").user(donor.getUsername()).password(PASSWORD))
                .andExpect(redirectedUrl("/lots"));
    }

    private int reserveAfter(CountDownLatch start, FoodLot lot, AppUser actor) throws Exception {
        start.await();
        return mvc.perform(post("/api/v1/lots/{id}/reservation", lot.getId()).with(user(actor)))
                .andReturn().getResponse().getStatus();
    }

    private UUID insertNotificationWithoutStoredLotId(UUID userId, String payload) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                insert into notifications (id, user_id, type, payload, is_read, created_at, event_id)
                values (?, ?, 'LOT_STATUS_CHANGED', ?, false, ?, ?)
                """)
                .params(id, userId, payload, clock.instant().atOffset(ZoneOffset.UTC), UUID.randomUUID())
                .update();
        return id;
    }

    private static ResultMatcher notificationLink(String path, UUID lotId) {
        return content().string(matchesPattern("(?s).*href=\"" + path + lotId + "\"\\s*>" + lotId + "</a>.*"));
    }

    private AppUser volunteer() {
        AppUser actor = account(AppRole.VOLUNTEER);
        VolunteerTestFixtures.insertVolunteer(jdbc, actor.getProfileId());
        return actor;
    }

    private AppUser account(AppRole role) {
        String username = role.name().toLowerCase() + '-' + UUID.randomUUID();
        return users.save(new AppUser(UUID.randomUUID(), username, encoder.encode(PASSWORD), role, UUID.randomUUID()));
    }

    private FoodLot readyLot() {
        return published(FoodCategory.BAKERY, 5, clock.instant().minusSeconds(60), clock.instant().plusSeconds(3600));
    }

    private FoodLot located(double latitude, double longitude) {
        FoodLot lot = readyLot();
        lot.setPickupLatitude(latitude);
        lot.setPickupLongitude(longitude);
        return lots.save(lot);
    }

    private FoodLot published(FoodCategory category, int weight, Instant from, Instant to) {
        FoodLot lot = new FoodLot(UUID.randomUUID());
        lot.setDonorOrgId(donor.getProfileId());
        lot.setTitle("Лот " + lot.getId());
        lot.setCategory(category);
        lot.setTotalWeightKg(BigDecimal.valueOf(weight));
        lot.setStorageCondition(StorageCondition.ROOM);
        lot.setPickupAddress("Київ");
        lot.setPickupFrom(from);
        lot.setPickupTo(to);
        lot.setCreatedAt(clock.instant());
        lot.setPublishedAt(clock.instant());
        lot.setStatus(LotStatus.PUBLISHED);
        lots.save(lot);
        VolunteerTestFixtures.assignTestPoint(jdbc, lot.getId());
        return lots.findById(lot.getId()).orElseThrow();
    }

    private void reserveAndExpire(FoodLot lot) throws Exception {
        mvc.perform(post("/api/v1/lots/{id}/reservation", lot.getId()).with(user(volunteer)))
                .andExpect(status().isCreated());
        expire(lot, false);
    }

    private void expire(FoodLot lot, boolean pickupEnded) {
        FoodLot current = lots.findById(lot.getId()).orElseThrow();
        current.setStatus(LotStatus.RESERVED);
        current.setReservedByVolunteerId(volunteer.getProfileId());
        current.setReservedUntil(clock.instant().minusSeconds(1));
        if (pickupEnded) {
            current.setPickupTo(clock.instant().minusSeconds(1));
        }
        lots.save(current);
        runExpiration();
    }

    private void runExpiration() {
        jdbc.sql("update shedlock set lock_until = timestamp '2000-01-01 00:00:00'").update();
        expirationJob.run();
    }

    private void awaitEventDelivery() throws Exception {
        // The single worker finishes the previously queued listeners before running this task.
        eventExecutor.submit(() -> {
        }).get(10, TimeUnit.SECONDS);
    }

    private long incidentCount(String table) {
        return jdbc.sql("select count(*) from " + table + " where volunteer_id = ?")
                .param(volunteer.getProfileId()).query(Long.class).single();
    }

    private Instant suspendedUntil() {
        return jdbc.sql("select suspended_until from volunteers where id = ?")
                .param(volunteer.getProfileId()).query(OffsetDateTime.class).optional()
                .map(OffsetDateTime::toInstant).orElse(null);
    }

    private DeliveryMetricsEvent transit(UUID lotId, LotStatus status, long hours) {
        Instant delivered = status == LotStatus.FAILED ? null : clock.instant().plusSeconds(hours * 3600);
        return new DeliveryMetricsEvent(UUID.randomUUID(), lotId, donor.getProfileId(), volunteer.getProfileId(),
                coordinator.getProfileId(), status, null, null, null, clock.instant(), delivered, null, false);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static class MutableClock extends Clock {
        private volatile Instant now = UTC_MONTH_END;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}

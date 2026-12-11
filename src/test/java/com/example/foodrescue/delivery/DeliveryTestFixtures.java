package com.example.foodrescue.delivery;

import com.example.foodrescue.TestPrincipals;
import com.example.foodrescue.TestProfiles;
import com.example.foodrescue.common.DemoData;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Test data is created through HTTP, with an explicit volunteer profile for the demo login.
 */
final class DeliveryTestFixtures {

    private static final String API = "/api/v1";

    private final MockMvc mvc;
    private final JdbcClient jdbc;
    private final UserDetailsService users;

    DeliveryTestFixtures(MockMvc mvc, JdbcClient jdbc, UserDetailsService users) {
        this.mvc = mvc;
        this.jdbc = jdbc;
        this.users = users;
    }

    static void ensureDemoVolunteer(JdbcClient jdbc) {
        if (jdbc.sql("select count(*) from volunteers where id = :id")
                .param("id", DemoData.DEMO_VOLUNTEER)
                .query(Long.class)
                .single()
                == 0L) {
            insertVolunteer(jdbc, DemoData.DEMO_VOLUNTEER);
        }
    }

    private static void insertVolunteer(JdbcClient jdbc, UUID volunteerId) {
        jdbc.sql("""
                        insert into volunteers
                        (id, version, full_name, email, phone, transport_type, activity_zone,
                         completed_deliveries, late_pickups, no_shows)
                        values (:id, 0, :name, :email, :phone, 'CAR', :zone, 0, 0, 0)
                        """)
                .param("id", volunteerId)
                .param("name", "Тестовий волонтер")
                .param("email", "delivery-" + UUID.randomUUID() + "@example.test")
                .param("phone", "+380501234567")
                .param("zone", "Київ")
                .update();
    }

    UUID createDraftLot() throws Exception {
        Instant now = Instant.now();
        String body =
                """
                        {"donorOrgId":"%s","title":"Доставка %s","category":"BAKERY",
                         "items":[{"name":"Хліб","quantity":5,"unit":"KG"}],
                         "totalWeightKg":5,"storageCondition":"ROOM","pickupAddress":"Київ, Тестова 1",
                         "pickupLatitude":50.45,"pickupLongitude":30.52,"pickupFrom":"%s","pickupTo":"%s"}
                        """
                        .formatted(
                                TestProfiles.DONOR_A,
                                UUID.randomUUID(),
                                now.plus(5, ChronoUnit.MINUTES),
                                now.plus(125, ChronoUnit.MINUTES));
        MvcResult result =
                mvc.perform(
                                post(API + "/lots")
                                        .with(TestPrincipals.donor(TestProfiles.DONOR_A))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(createdWithDiagnostics())
                        .andReturn();
        return UUID.fromString(result.getResponse().getHeader("Location").replaceAll("^.*/", ""));
    }

    UUID createPublishedLot() throws Exception {
        UUID id = createDraftLot();
        mvc.perform(post(API + "/lots/" + id + "/publication").with(TestPrincipals.donor(TestProfiles.DONOR_A)))
                .andExpect(status().isOk());
        return id;
    }

    UUID reserveLot() throws Exception {
        return reserveLot(demoVolunteerForReservation());
    }

    private RequestPostProcessor demoVolunteerForReservation() {
        ensureDemoVolunteer(jdbc);
        jdbc.sql("update food_lots set status = 'PUBLISHED', reserved_by_volunteer_id = null,"
                        + " reserved_until = null, pickup_target_at = null"
                        + " where reserved_by_volunteer_id = :id and status = 'RESERVED'")
                .param("id", DemoData.DEMO_VOLUNTEER)
                .update();
        return user(users.loadUserByUsername("volunteer1"));
    }

    private UUID reserveLot(RequestPostProcessor volunteer) throws Exception {
        UUID id = createPublishedLot();
        assign(id, createPoint("BAKERY"));
        mvc.perform(post(API + "/lots/" + id + "/reservation").with(volunteer))
                .andExpect(createdWithDiagnostics());
        Instant pickupNow = Instant.now();
        jdbc.sql(
                        "update food_lots set pickup_from=:start,pickup_to=:end,reserved_until=:until where"
                                + " id=:id")
                .param("start", Timestamp.from(pickupNow.minusSeconds(60)))
                .param("end", Timestamp.from(pickupNow.plusSeconds(3600)))
                .param("until", Timestamp.from(pickupNow.plusSeconds(1800)))
                .param("id", id)
                .update();
        return id;
    }

    String pointBody(String name, String category) {
        return """
                {"organizationId":"%s","name":"%s","address":"Київ, Доставка 2",
                 "workingHours":"09:00-18:00","acceptedCategories":["%s"]}
                """
                .formatted(DeliveryOrganizationTestConfiguration.FUND, name, category);
    }

    UUID createPoint(String category) throws Exception {
        String name = "Пункт " + UUID.randomUUID();
        MvcResult result =
                mvc.perform(
                                post(API + "/destination-points")
                                        .with(user(DeliveryPrincipal.coordinator()))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(pointBody(name, category)))
                        .andExpect(createdWithDiagnostics())
                        .andReturn();
        return UUID.fromString(result.getResponse().getHeader("Location").replaceAll("^.*/", ""));
    }

    void assign(UUID lotId, UUID pointId) throws Exception {
        mvc.perform(post(API + "/lots/" + lotId + "/destination")
                        .with(user(DeliveryPrincipal.coordinator()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"destinationPointId\":\"" + pointId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.destinationPointId")
                        .value(pointId.toString()));
    }

    UUID assignedPoint(UUID lotId) {
        return jdbc.sql("select destination_point_id from food_lots where id = :id")
                .param("id", lotId).query(UUID.class).single();
    }

    MvcResult pickup(UUID id) throws Exception {
        // Move the test clock's business window without sleeping; publication/reservation were already
        // checked.
        Instant now = Instant.now();
        jdbc.sql(
                        "update food_lots set pickup_from=:start, pickup_to=:end, reserved_until=:until where"
                                + " id=:id")
                .param("start", Timestamp.from(now.minusSeconds(60)))
                .param("end", Timestamp.from(now.plusSeconds(3600)))
                .param("until", Timestamp.from(now.plusSeconds(1800)))
                .param("id", id)
                .update();
        return mvc.perform(
                        post(API + "/lots/" + id + "/pickup")
                                .with(TestPrincipals.donor(TestProfiles.DONOR_A))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"actualWeightKg\":5}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    MvcResult deliver(UUID id, UUID pointId) throws Exception {
        return deliver(id, pointId, user(users.loadUserByUsername("volunteer1")));
    }

    private MvcResult deliver(UUID id, UUID pointId, RequestPostProcessor volunteer) throws Exception {
        return mvc.perform(
                        post(API + "/lots/" + id + "/delivery")
                                .with(volunteer)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"destinationPointId\":\"" + pointId + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    UUID createDeliveredLot() throws Exception {
        return createDeliveredLot(demoVolunteerForReservation());
    }

    UUID createDeliveredLotWithFreshVolunteer() throws Exception {
        UUID volunteerId = UUID.randomUUID();
        insertVolunteer(jdbc, volunteerId);
        return createDeliveredLot(user(new DeliveryPrincipal(volunteerId, "VOLUNTEER", "webhook-volunteer")));
    }

    private UUID createDeliveredLot(RequestPostProcessor volunteer) throws Exception {
        UUID id = reserveLot(volunteer);
        pickup(id);
        deliver(id, assignedPoint(id), volunteer);
        return id;
    }

    private static ResultMatcher createdWithDiagnostics() {
        return result -> assertThat(result.getResponse().getStatus())
                .as("POST %s; response: %s", result.getRequest().getRequestURI(),
                        result.getResponse().getContentAsString())
                .isEqualTo(HttpStatus.CREATED.value());
    }

    String confirmationCode(UUID id) {
        return jdbc.sql("select confirmation_code from deliveries where lot_id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    MvcResult confirm(UUID id) throws Exception {
        return mvc.perform(
                        post(API + "/lots/" + id + "/confirmation")
                                .with(user(DeliveryPrincipal.coordinator()))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"confirmationCode\":\""
                                                + confirmationCode(id)
                                                + "\",\"receivedWeightKg\":5}"))
                .andExpect(status().isOk())
                .andReturn();
    }
}

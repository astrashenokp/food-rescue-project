package com.example.foodrescue.volunteer;

import com.example.foodrescue.BrowserTestSupport;
import com.example.foodrescue.E2ETest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.common.DemoData;
import com.example.foodrescue.security.user.AppRole;
import com.example.foodrescue.security.user.AppUser;
import com.example.foodrescue.security.user.UserRepository;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

@E2ETest
class ReservationUiE2EIT extends BrowserTestSupport {

    @Value("${foodrescue.demo.passwords.volunteer1}")
    String volunteerPassword;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    UserRepository users;

    @Autowired
    PasswordEncoder passwordEncoder;

    private UUID volunteerId;
    private UUID userId;
    private String username;

    @BeforeEach
    void prepareVolunteer() {
        volunteerId = UUID.randomUUID();
        userId = UUID.randomUUID();
        username = "reservation-" + userId;
        VolunteerTestFixtures.insertVolunteer(jdbc, volunteerId);
        jdbc.sql("update volunteers set center_latitude = ?, center_longitude = ?, radius_km = ? where id = ?")
                .params(50.45, 30.52, 15.0, volunteerId).update();
        TestOrganizations.put(jdbc, DemoData.DONOR, "DONOR", true);
        users.save(new AppUser(userId, username, passwordEncoder.encode(volunteerPassword),
                AppRole.VOLUNTEER, volunteerId));
    }

    @AfterEach
    void removeTestAccount() {
        if (userId != null) {
            users.deleteById(userId);
        }
    }

    @Test
    void volunteer_ShouldReserveLotOnReservationsPage() {
        String title = VolunteerTestFixtures.uniqueTitle();
        UUID lotId = VolunteerTestFixtures.insertLot(jdbc, title, "PUBLISHED", null);
        loginAs(username, volunteerPassword);
        ReservationPages reservations = new ReservationPages(page);

        reservations.open();
        reservations.chooseLot(title);
        reservations.reserve();

        assertThat(reservations.alert()).containsText("Лот зарезервовано.");
        assertThat(reservations.rowWithTitle(title)).isVisible();
        Assertions.assertThat(jdbc.sql("select reserved_by_volunteer_id from food_lots where id = ?")
                        .param(lotId).query(UUID.class).single())
                .isEqualTo(volunteerId);
        Assertions.assertThat(jdbc.sql("select status from food_lots where id = ?")
                        .param(lotId).query(String.class).single())
                .isEqualTo("RESERVED");
    }
}

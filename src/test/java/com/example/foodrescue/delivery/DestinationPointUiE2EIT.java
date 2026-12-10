package com.example.foodrescue.delivery;

import com.example.foodrescue.BrowserTestSupport;
import com.example.foodrescue.E2ETest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.util.UUID;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

@E2ETest
@org.springframework.context.annotation.Import(DeliveryOrganizationTestConfiguration.class)
class DestinationPointUiE2EIT extends BrowserTestSupport {
    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.jdbc.core.simple.JdbcClient jdbc;

    @org.springframework.beans.factory.annotation.Autowired
    org.springframework.security.crypto.password.PasswordEncoder encoder;

    @Value("${foodrescue.demo.passwords.coordinator1}")
    String coordinatorPassword;

    @Test
    void coordinator_ShouldCreateDestinationPointAndSeeItOnList() {
        String name = "Їдальня " + UUID.randomUUID();
        loginAs(
                DeliveryE2EAccounts.create(
                        jdbc,
                        encoder,
                        "COORDINATOR",
                        DeliveryOrganizationTestConfiguration.FUND,
                        coordinatorPassword),
                coordinatorPassword);
        DestinationPointPages points = new DestinationPointPages(page);

        points.openCreateForm();
        points.fillForm(name);
        points.submit();

        assertThat(points.successMessage()).isVisible();
        assertThat(points.rowWithName(name)).isVisible();
    }
}

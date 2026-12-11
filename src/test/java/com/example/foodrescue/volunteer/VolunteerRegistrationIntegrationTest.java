package com.example.foodrescue.volunteer;

import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.common.ProfileOwner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
@TestPropertySource(properties = "foodrescue.registration.admin-phone=+380440000099")
class VolunteerRegistrationIntegrationTest {
    private static final String PASSWORD = "volunteer-test-password";
    private final String username = "reg_" + UUID.randomUUID();
    private final String email = username + "@example.com";

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired UserDetailsService users;
    @Autowired PasswordEncoder encoder;

    @AfterEach
    void deleteAccount() {
        jdbc.sql("delete from app_users where username = :username").param("username", username).update();
    }

    @Test
    void anonymousCanRegisterThenLogInAsVolunteerWithOwnProfile() throws Exception {
        mvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"));
        for (String role : new String[]{"donor", "coordinator"}) {
            mvc.perform(get("/register").param("role", role))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("registrationRole", role))
                    .andExpect(model().attributeDoesNotExist("form"))
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("+380440000099")));
        }
        mvc.perform(get("/register").param("role", "unknown"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("registrationRole", "volunteer"))
                .andExpect(model().attributeExists("form"));
        mvc.perform(registration(username, email).param("role", "ADMIN").with(csrf()))
                .andExpect(redirectedUrl("/login?registered"));

        var account = users.loadUserByUsername(username);
        assertThat(account.getAuthorities()).extracting("authority").containsExactly("ROLE_VOLUNTEER");
        assertThat(account.getPassword()).isNotEqualTo(PASSWORD);
        assertThat(encoder.matches(PASSWORD, account.getPassword())).isTrue();
        UUID profileId = ((ProfileOwner) account).getProfileId();
        assertThat(jdbc.sql("select email from volunteers where id = :id")
                .param("id", profileId).query(String.class).single()).isEqualTo(email);

        mvc.perform(post("/login").with(csrf()).param("username", username).param("password", PASSWORD))
                .andExpect(authenticated().withRoles("VOLUNTEER"))
                .andExpect(redirectedUrl("/reservations"));
        mvc.perform(get("/volunteer/profile").with(user(account)))
                .andExpect(status().isOk());
    }

    @Test
    void csrfIsRequired() throws Exception {
        mvc.perform(registration(username, email)).andExpect(status().isForbidden());
        assertThat(countProfiles(email)).isZero();
    }

    @Test
    void invalidConfirmationDoesNotCreateProfile() throws Exception {
        mvc.perform(registration(username, email, "another-password").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "passwordConfirmation"));
        assertThat(countProfiles(email)).isZero();
    }

    @Test
    void duplicateUsernameRollsBackNewVolunteerProfile() throws Exception {
        mvc.perform(registration(username, email).with(csrf()))
                .andExpect(redirectedUrl("/login?registered"));
        String otherEmail = "other-" + email;
        mvc.perform(registration(username, otherEmail).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasErrors("form"));
        assertThat(countProfiles(otherEmail)).isZero();
    }

    @Test
    void duplicateEmailDoesNotCreateAnotherAccount() throws Exception {
        mvc.perform(registration(username, email).with(csrf()))
                .andExpect(redirectedUrl("/login?registered"));
        String otherUsername = "other_" + username;
        mvc.perform(registration(otherUsername, email).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasErrors("form"));
        assertThat(jdbc.sql("select count(*) from app_users where username = :username")
                .param("username", otherUsername).query(Long.class).single()).isZero();
    }

    private long countProfiles(String address) {
        return jdbc.sql("select count(*) from volunteers where email = :email")
                .param("email", address).query(Long.class).single();
    }

    private MockHttpServletRequestBuilder registration(String login, String address) {
        return registration(login, address, PASSWORD);
    }

    private MockHttpServletRequestBuilder registration(String login, String address, String confirmation) {
        return post("/register").param("username", login).param("password", PASSWORD)
                .param("passwordConfirmation", confirmation).param("fullName", "Тестовий волонтер")
                .param("email", address).param("phone", "+380501234567")
                .param("transportType", "FOOT").param("activityZone", "Київ");
    }
}

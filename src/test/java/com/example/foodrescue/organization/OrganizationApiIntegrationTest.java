package com.example.foodrescue.organization;

import com.example.foodrescue.AsAdmin;
import com.example.foodrescue.AsCoordinatorA;
import com.example.foodrescue.AsDonorA;
import com.example.foodrescue.AsDonorB;
import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.TestProfiles;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class OrganizationApiIntegrationTest {

    private static final String ORGANIZATIONS = "/api/v1/organizations";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    @AsAdmin
    void create_AsAdmin_ReturnsCreatedAndSavesUnverifiedRow() throws Exception {
        String taxId = uniqueTaxId();

        String location = mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json(taxId)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", org.hamcrest.Matchers.startsWith(ORGANIZATIONS + "/")))
                .andReturn().getResponse().getHeader("Location");

        UUID id = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
        assertThat(jdbc.sql("select verified from organizations where id = ?").param(id).query(Boolean.class).single())
                .isFalse();
        assertThat(jdbc.sql("select tax_id from organizations where id = ?").param(id).query(String.class).single())
                .isEqualTo(taxId);
    }

    @Test
    @AsAdmin
    void create_DuplicateTaxId_ReturnsConflict() throws Exception {
        String taxId = uniqueTaxId();
        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json(taxId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json(taxId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @AsAdmin
    void create_InvalidTaxIdAndPhone_ReturnsBadRequestWithFieldErrors() throws Exception {
        String body = json("12").replace("+380441112233", "123");

        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.taxId").exists())
                .andExpect(jsonPath("$.errors.contactPhone").exists());
    }

    @Test
    @AsAdmin
    void create_OnlyLatitude_ReturnsUnprocessableEntity() throws Exception {
        String body = json(uniqueTaxId()).replace("\"longitude\":30.5", "\"longitude\":null");

        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(body))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    @AsDonorA
    void create_AsDonor_ReturnsForbidden() throws Exception {
        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json(uniqueTaxId())))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithAnonymousUser
    void create_WithoutLogin_ReturnsUnauthorized() throws Exception {
        mockMvc.perform(post(ORGANIZATIONS).contentType(MediaType.APPLICATION_JSON).content(json(uniqueTaxId())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @AsAdmin
    void verify_AsAdmin_ChangesFlagBothWays() throws Exception {
        UUID id = TestProfiles.DONOR_B;
        TestOrganizations.put(jdbc, id, "DONOR", false);

        mockMvc.perform(post(ORGANIZATIONS + "/" + id + "/verification")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verified\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));
        assertThat(jdbc.sql("select verified from organizations where id = ?").param(id).query(Boolean.class).single())
                .isTrue();

        mockMvc.perform(post(ORGANIZATIONS + "/" + id + "/verification")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verified\":false}"))
                .andExpect(jsonPath("$.verified").value(false));
    }

    @Test
    @AsDonorA
    void verify_AsDonor_ReturnsForbiddenAndKeepsFlag() throws Exception {
        UUID id = TestProfiles.DONOR_B;
        TestOrganizations.put(jdbc, id, "DONOR", false);

        mockMvc.perform(post(ORGANIZATIONS + "/" + id + "/verification")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verified\":true}"))
                .andExpect(status().isForbidden());

        assertThat(jdbc.sql("select verified from organizations where id = ?").param(id).query(Boolean.class).single())
                .isFalse();
    }

    @Test
    @AsAdmin
    void findAll_AsAdmin_ContainsDemoOrganizations() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + TestProfiles.DONOR_A + "')].verified").value(true))
                .andExpect(jsonPath("$[?(@.id=='" + TestProfiles.FUND_A + "')].type").value("FUND"));
    }

    @Test
    @AsDonorA
    void findAll_AsDonor_ReturnsForbidden() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS)).andExpect(status().isForbidden());
    }

    @Test
    @AsDonorA
    void getOwn_AsDonor_ReturnsOwnOrganization() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS + "/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(TestProfiles.DONOR_A.toString()))
                .andExpect(jsonPath("$.type").value("DONOR"));
    }

    @Test
    @AsCoordinatorA
    void getById_AsCoordinatorOfFund_ReturnsOwnFund() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS + "/" + TestProfiles.FUND_A))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("FUND"));
    }

    @Test
    @AsDonorB
    void getById_AsDonorOfAnotherOrganization_ReturnsForbidden() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS + "/" + TestProfiles.DONOR_A)).andExpect(status().isForbidden());
    }

    @Test
    @AsDonorB
    void getOwn_WhenOrganizationRowIsMissing_ReturnsNotFound() throws Exception {
        mockMvc.perform(get(ORGANIZATIONS + "/me")).andExpect(status().isNotFound());
    }

    @Test
    @AsAdmin
    void update_AsAdmin_ChangesNameAndAddress() throws Exception {
        UUID id = TestProfiles.DONOR_B;
        TestOrganizations.put(jdbc, id, "DONOR", false);
        String body = json("33333333").replace("Пекарня «Хлібна»", "Нова назва");

        mockMvc.perform(put(ORGANIZATIONS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Нова назва"));

        assertThat(jdbc.sql("select city from organizations where id = ?").param(id).query(String.class).single())
                .isEqualTo("Київ");
    }

    @Test
    @AsAdmin
    void update_UnknownOrganization_ReturnsNotFound() throws Exception {
        mockMvc.perform(put(ORGANIZATIONS + "/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json("44444444")))
                .andExpect(status().isNotFound());
    }

    private String uniqueTaxId() {
        return String.valueOf(10_000_000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(80_000_000));
    }

    private String json(String taxId) {
        return """
                {"name":"Пекарня «Хлібна»","type":"DONOR","taxId":"%s","contactPhone":"+380441112233",
                "city":"Київ","street":"вул. Хлібна","building":"2","latitude":50.45,"longitude":30.5}
                """.formatted(taxId);
    }
}

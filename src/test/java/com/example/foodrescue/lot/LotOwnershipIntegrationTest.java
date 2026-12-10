package com.example.foodrescue.lot;

import com.example.foodrescue.AsDonorA;
import com.example.foodrescue.IntegrationTest;
import com.example.foodrescue.TestOrganizations;
import com.example.foodrescue.TestPrincipals;
import com.example.foodrescue.TestProfiles;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class LotOwnershipIntegrationTest {

    private static final String LOTS = "/api/v1/lots";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Test
    void update_ForeignDonor_ShouldReturnForbiddenAndKeepLot() throws Exception {
        UUID id = createLotAsDonorA();

        mockMvc.perform(put(LOTS + "/" + id).with(TestPrincipals.donor(TestProfiles.DONOR_B))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lotJson(TestProfiles.DONOR_B, "Чужа назва")))
                .andExpect(status().isForbidden());

        assertThat(column(id, "title")).isNotEqualTo("Чужа назва");
        assertThat(column(id, "donor_org_id")).isEqualTo(TestProfiles.DONOR_A.toString());
    }

    @Test
    void publishCancelAndDelete_ForeignDonor_ShouldReturnForbiddenAndKeepStatus() throws Exception {
        UUID id = createLotAsDonorA();

        mockMvc.perform(post(LOTS + "/" + id + "/publication").with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(LOTS + "/" + id + "/cancellation").with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(LOTS + "/" + id).with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isForbidden());

        assertThat(column(id, "status")).isEqualTo("DRAFT");
    }

    @Test
    void get_ForeignDonor_ShouldReturnForbidden() throws Exception {
        UUID id = createLotAsDonorA();

        mockMvc.perform(get(LOTS + "/" + id).with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(LOTS + "/" + id).with(TestPrincipals.donor(TestProfiles.DONOR_A)))
                .andExpect(status().isOk());
    }

    @Test
    void list_Donor_ShouldContainOnlyOwnLots() throws Exception {
        UUID id = createLotAsDonorA();

        mockMvc.perform(get(LOTS).with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id)).isEmpty());
        mockMvc.perform(get(LOTS).with(TestPrincipals.donor(TestProfiles.DONOR_A)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(id)).isNotEmpty());
    }

    @Test
    void items_ForeignDonor_ShouldReturnForbidden() throws Exception {
        UUID id = createLotAsDonorA();
        String item = "{\"name\":\"Молоко\",\"quantity\":2,\"unit\":\"LITER\"}";

        mockMvc.perform(post(LOTS + "/" + id + "/items").with(TestPrincipals.donor(TestProfiles.DONOR_B))
                        .contentType(MediaType.APPLICATION_JSON).content(item))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(LOTS + "/" + id + "/items").with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isForbidden());

        assertThat(jdbc.sql("select count(*) from food_items where lot_id = ?").param(id).query(Long.class).single())
                .isEqualTo(1L);
    }

    @Test
    void create_SubstitutedDonorOrgId_ShouldReturnForbiddenAndSaveNothing() throws Exception {
        long before = countLots();

        mockMvc.perform(post(LOTS).with(TestPrincipals.donor(TestProfiles.DONOR_A))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lotJson(TestProfiles.DONOR_B, "Підміна")))
                .andExpect(status().isForbidden());

        assertThat(countLots()).isEqualTo(before);
    }

    @Test
    void create_DonorWithoutProfile_ShouldReturnForbidden() throws Exception {
        mockMvc.perform(post(LOTS).with(TestPrincipals.donor(null))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lotJson(TestProfiles.DONOR_A, "Без профілю")))
                .andExpect(status().isForbidden());
    }

    @Test
    void publish_UnverifiedDonor_ShouldReturnUnprocessableAndKeepDraft() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_B, "DONOR", false);
        UUID id = createLot(TestProfiles.DONOR_B, TestPrincipals.donor(TestProfiles.DONOR_B));

        mockMvc.perform(post(LOTS + "/" + id + "/publication").with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isUnprocessableContent());

        assertThat(column(id, "status")).isEqualTo("DRAFT");
    }

    @Test
    void publish_VerifiedDonor_ShouldPublish() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_B, "DONOR", true);
        UUID id = createLot(TestProfiles.DONOR_B, TestPrincipals.donor(TestProfiles.DONOR_B));

        mockMvc.perform(post(LOTS + "/" + id + "/publication").with(TestPrincipals.donor(TestProfiles.DONOR_B)))
                .andExpect(status().isOk());

        assertThat(column(id, "status")).isEqualTo("PUBLISHED");
    }

    @Test
    @AsDonorA
    void history_ShouldRecordCreationAndAuthorOfEveryChange() throws Exception {
        UUID id = createLotAsCurrentUser();

        mockMvc.perform(post(LOTS + "/" + id + "/publication")).andExpect(status().isOk());
        mockMvc.perform(post(LOTS + "/" + id + "/cancellation")).andExpect(status().isOk());

        List<Map<String, Object>> rows = jdbc.sql("""
                        select from_status, to_status, changed_by_user_id from lot_status_history
                        where lot_id = ? order by id
                        """).param(id).query().listOfRows();
        assertThat(rows).extracting(row -> row.get("to_status")).containsExactly("DRAFT", "PUBLISHED", "CANCELLED");
        assertThat(rows.getFirst().get("from_status")).isNull();
        assertThat(rows).extracting(row -> row.get("changed_by_user_id"))
                .containsOnly(TestProfiles.USER_DONOR_A);
    }

    private UUID createLotAsDonorA() throws Exception {
        return createLot(TestProfiles.DONOR_A, TestPrincipals.donor(TestProfiles.DONOR_A));
    }

    private UUID createLot(UUID donorOrgId,
                           org.springframework.test.web.servlet.request.RequestPostProcessor principal)
            throws Exception {
        ResultActions result = mockMvc.perform(post(LOTS).with(principal)
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                        .content(lotJson(donorOrgId, "Лот " + UUID.randomUUID())))
                .andExpect(status().isCreated());
        return idFrom(result);
    }

    private UUID createLotAsCurrentUser() throws Exception {
        ResultActions result = mockMvc.perform(post(LOTS).contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .content(lotJson(TestProfiles.DONOR_A, "Лот " + UUID.randomUUID())))
                .andExpect(status().isCreated());
        return idFrom(result);
    }

    private UUID idFrom(ResultActions result) {
        String location = result.andReturn().getResponse().getHeader("Location");
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }

    private long countLots() {
        return jdbc.sql("select count(*) from food_lots").query(Long.class).single();
    }

    private String column(UUID id, String column) {
        return jdbc.sql("select cast(" + column + " as varchar) from food_lots where id = ?").param(id)
                .query(String.class).single();
    }

    private String lotJson(UUID donorOrgId, String title) {
        Instant now = Instant.now();
        return """
                {"donorOrgId":"%s","title":"%s","category":"BAKERY",
                "items":[{"name":"Хліб","quantity":5,"unit":"KG"}],
                "totalWeightKg":5,"storageCondition":"ROOM","pickupAddress":"Київ, вул. Хлібна, 1",
                "pickupFrom":"%s","pickupTo":"%s"}
                """.formatted(donorOrgId, title, now.plus(2, ChronoUnit.HOURS), now.plus(4, ChronoUnit.HOURS));
    }
}

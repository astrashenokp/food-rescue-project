package com.example.foodrescue.lot;

import com.example.foodrescue.*;
import com.example.foodrescue.common.DeliveryMetricsEvent;
import com.example.foodrescue.common.LotRepository;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.internal.projection.DeliveryProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class LotWebFlowIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    LotRepository lotRepository;

    @Autowired
    DeliveryProjection projection;

    @Test
    @AsDonorA
    void create_WithTwoItemsAndCoordinates_ShouldShowDetailsWithItemsAndHistory() throws Exception {
        String title = uniqueTitle();

        String location = mockMvc.perform(form("/lots", title).with(csrf())
                        .param("items[1].name", "Булочки").param("items[1].quantity", "12")
                        .param("items[1].unit", "PIECE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"))
                .andReturn().getResponse().getRedirectedUrl();

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/details"))
                .andExpect(content().string(containsString(title)))
                .andExpect(content().string(containsString("Хліб")))
                .andExpect(content().string(containsString("Булочки")))
                .andExpect(content().string(containsString("50.45")))
                .andExpect(content().string(containsString("Ви")))
                .andExpect(content().string(containsString("Опублікувати")));
        assertThat(jdbc.sql("select count(*) from food_items where lot_id in (select id from food_lots where title = ?)")
                .param(title).query(Long.class).single()).isEqualTo(2L);
    }

    @Test
    @AsDonorA
    void create_PartiallyFilledItemRow_ShouldShowFieldErrorsAndSaveNothing() throws Exception {
        String title = uniqueTitle();

        mockMvc.perform(form("/lots", title).with(csrf()).param("items[1].name", "Булочки"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/create-form"))
                .andExpect(model().attributeHasFieldErrors("form", "items[1].quantity", "items[1].unit"));

        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void create_InvalidItemFields_ShouldShowErrorsOnOriginalRow() throws Exception {
        String title = uniqueTitle();
        mockMvc.perform(form("/lots", title).with(csrf())
                        .param("items[2].name", "x".repeat(101))
                        .param("items[2].quantity", "1.001")
                        .param("items[2].unit", "KG")
                        .param("items[2].bestBefore", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/create-form"))
                .andExpect(model().attributeHasFieldErrors("form", "items[2].name",
                        "items[2].quantity", "items[2].bestBefore"))
                .andExpect(content().string(containsString("Термін придатності не може бути в минулому")));
        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void edit_ExpiredItem_ShouldKeepExistingLot() throws Exception {
        UUID id = createDraft();
        String title = uniqueTitle();
        mockMvc.perform(form("/lots/" + id + "/edit", title).with(csrf())
                        .param("items[0].bestBefore", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/edit-form"))
                .andExpect(model().attributeHasFieldErrors("form", "items[0].bestBefore"));
        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void create_SmallPositiveQuantity_ShouldAcceptTwoDecimalPlaces() throws Exception {
        String title = uniqueTitle();
        mockMvc.perform(form("/lots", title).with(csrf())
                        .param("items[2].name", "Спеції")
                        .param("items[2].quantity", "0.01")
                        .param("items[2].unit", "KG"))
                .andExpect(status().is3xxRedirection());
        assertThat(jdbc.sql("select quantity from food_items where name = ? and lot_id in (select id from food_lots where title = ?)")
                .param("Спеції").param(title).query(BigDecimal.class).single()).isEqualByComparingTo("0.01");
    }

    @Test
    @AsDonorA
    void create_WithoutItems_ShouldAskForAtLeastOne() throws Exception {
        String title = uniqueTitle();
        MockHttpServletRequestBuilder request = post("/lots").with(csrf())
                .param("title", title).param("category", "BAKERY").param("totalWeightKg", "5")
                .param("storageCondition", "ROOM").param("pickupAddress", "Київ")
                .param("pickupFrom", from(2).toString()).param("pickupTo", from(4).toString());

        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "items[0].name"));

        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void create_OnlyLatitude_ShouldShowValidationErrorOnForm() throws Exception {
        String title = uniqueTitle();

        mockMvc.perform(formWithoutCoordinates("/lots", title, "Хліб").with(csrf()).param("pickupLatitude", "50.45"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/create-form"))
                .andExpect(model().attributeHasFieldErrors("form", "pickupLongitude"));

        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void create_WithoutMapPoint_ShouldRejectBothCoordinates() throws Exception {
        String title = uniqueTitle();
        mockMvc.perform(formWithoutCoordinates("/lots", title, "Хліб").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "pickupLatitude", "pickupLongitude"));
        assertThat(countByTitle(title)).isZero();
    }

    @Test
    @AsDonorA
    void edit_ShouldPrefillFormAndSaveChanges() throws Exception {
        UUID id = createDraft();

        mockMvc.perform(get("/lots/" + id + "/edit"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/edit-form"))
                .andExpect(content().string(containsString("Хліб")));

        mockMvc.perform(form("/lots/" + id + "/edit", "Нова назва", "Круасани").with(csrf()))
                .andExpect(redirectedUrl("/lots/" + id))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(jdbc.sql("select title from food_lots where id = ?").param(id).query(String.class).single())
                .isEqualTo("Нова назва");
        assertThat(jdbc.sql("select name from food_items where lot_id = ?").param(id).query(String.class).single())
                .isEqualTo("Круасани");
    }

    @Test
    @AsDonorA
    void edit_PublishedLot_ShouldShowBusinessErrorAndKeepTitle() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", true);
        UUID id = createDraft();
        mockMvc.perform(post("/lots/" + id + "/publication").with(csrf())).andExpect(status().is3xxRedirection());

        mockMvc.perform(form("/lots/" + id + "/edit", "Інша назва").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/edit-form"))
                .andExpect(model().attributeHasErrors("form"));

        assertThat(jdbc.sql("select title from food_lots where id = ?").param(id).query(String.class).single())
                .isNotEqualTo("Інша назва");
    }

    @Test
    void foreignDonor_ShouldGetForbiddenOnDetailsEditAndActions() throws Exception {
        UUID id = createDraftAsDonorA();
        var other = TestPrincipals.donor(TestProfiles.DONOR_B);

        mockMvc.perform(get("/lots/" + id).with(other)).andExpect(status().isForbidden());
        mockMvc.perform(get("/lots/" + id + "/edit").with(other)).andExpect(status().isForbidden());
        mockMvc.perform(form("/lots/" + id + "/edit", "Чужа назва").with(other).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/lots/" + id + "/publication").with(other).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/lots/" + id + "/cancellation").with(other).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/lots/" + id + "/deletion").with(other).with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(jdbc.sql("select status from food_lots where id = ?").param(id).query(String.class).single())
                .isEqualTo("DRAFT");
    }

    @Test
    @AsDonorA
    void list_ShouldContainOwnLotsOnlyAndRespectStatusFilter() throws Exception {
        UUID mine = createDraft();
        UUID foreign = lotRepository.save(LotTestData.lot(TestProfiles.DONOR_B, LotStatus.DRAFT, Instant.now(), 1)).getId();

        mockMvc.perform(get("/lots"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/lots/" + mine)))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("/lots/" + foreign))));
        mockMvc.perform(get("/lots"))
                .andExpect(content().string(containsString("/lots/" + mine + "/publication")))
                .andExpect(content().string(containsString("/lots/" + mine + "/edit")));
        mockMvc.perform(get("/lots").param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("/lots/" + mine))));
    }

    @Test
    @AsDonorA
    void publish_VerifiedDonor_ShouldPublishAndShowMessage() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", true);
        UUID id = createDraft();

        mockMvc.perform(post("/lots/" + id + "/publication").with(csrf()))
                .andExpect(redirectedUrl("/lots/" + id))
                .andExpect(flash().attribute("successMessage", "Лот опубліковано."));

        assertThat(statusOf(id)).isEqualTo("PUBLISHED");
    }

    @Test
    @AsDonorA
    void publish_UnverifiedDonor_ShouldShowErrorAndKeepDraft() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", false);
        UUID id = createDraft();

        mockMvc.perform(post("/lots/" + id + "/publication").with(csrf()))
                .andExpect(redirectedUrl("/lots/" + id))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(statusOf(id)).isEqualTo("DRAFT");
    }

    @Test
    @AsDonorA
    void cancelAndDelete_ShouldWorkOnDraftAndReportErrorsForPublished() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", true);
        UUID toDelete = createDraft();
        UUID toCancel = createDraft();
        UUID published = createDraft();
        mockMvc.perform(post("/lots/" + published + "/publication").with(csrf()));

        mockMvc.perform(post("/lots/" + toDelete + "/deletion").with(csrf()))
                .andExpect(redirectedUrl("/lots"))
                .andExpect(flash().attributeExists("successMessage"));
        mockMvc.perform(post("/lots/" + toCancel + "/cancellation").with(csrf()))
                .andExpect(flash().attribute("successMessage", "Лот скасовано."));
        mockMvc.perform(post("/lots/" + published + "/deletion").with(csrf()))
                .andExpect(redirectedUrl("/lots/" + published))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(lotRepository.existsById(toDelete)).isFalse();
        assertThat(statusOf(toCancel)).isEqualTo("CANCELLED");
        assertThat(statusOf(published)).isEqualTo("PUBLISHED");
    }

    @Test
    @AsDonorA
    void details_ReservedLotOfOwner_ShouldLinkToDeliveryPage() throws Exception {
        UUID id = lotRepository.save(LotTestData.lot(TestProfiles.DONOR_A, LotStatus.RESERVED, Instant.now(), 1)).getId();

        mockMvc.perform(get("/lots/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/deliveries/" + id)));
    }

    @Test
    void moderation_AdminApproves_ShouldPublishLotAndRejectReturnsDraft() throws Exception {
        TestOrganizations.put(jdbc, TestProfiles.DONOR_A, "DONOR", true);
        UUID approved = pending();
        UUID rejected = pending();
        var admin = TestPrincipals.admin();

        mockMvc.perform(get("/lots/moderation").with(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/lots/" + approved)));
        mockMvc.perform(post("/lots/" + approved + "/approval").with(admin).with(csrf())
                        .param("approved", "true").param("comment", "Усе гаразд"))
                .andExpect(redirectedUrl("/lots/moderation"))
                .andExpect(flash().attributeExists("successMessage"));
        mockMvc.perform(post("/lots/" + rejected + "/approval").with(admin).with(csrf())
                        .param("approved", "false").param("comment", "Уточніть вагу"))
                .andExpect(redirectedUrl("/lots/moderation"));
        mockMvc.perform(post("/lots/" + approved + "/approval").with(admin).with(csrf()).param("approved", "true"))
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(statusOf(approved)).isEqualTo("PUBLISHED");
        assertThat(statusOf(rejected)).isEqualTo("DRAFT");
    }

    @Test
    void complaint_CoordinatorOfReceivingFund_ShouldSubmitAndAdminReviewsFromModeration() throws Exception {
        UUID lot = lotRepository.save(LotTestData.lot(UUID.randomUUID(), LotStatus.CONFIRMED, Instant.now(), 1)).getId();
        Instant at = Instant.now();
        projection.apply(new DeliveryMetricsEvent(UUID.randomUUID(), lot, UUID.randomUUID(), UUID.randomUUID(),
                TestProfiles.FUND_A, LotStatus.CONFIRMED, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, at, at, at,
                false));
        var fund = TestPrincipals.coordinator(TestProfiles.FUND_A);

        mockMvc.perform(get("/lots/" + lot).with(fund))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Скарга на якість")));
        mockMvc.perform(post("/lots/" + lot + "/complaints").with(fund).with(csrf()).param("description", "ab"))
                .andExpect(flash().attributeExists("errorMessage"));
        mockMvc.perform(post("/lots/" + lot + "/complaints").with(fund).with(csrf())
                        .param("description", "Хліб був черствий"))
                .andExpect(flash().attribute("successMessage", "Скаргу подано."));
        mockMvc.perform(post("/lots/" + lot + "/complaints").with(fund).with(csrf())
                        .param("description", "Хліб був черствий"))
                .andExpect(flash().attributeExists("errorMessage"));

        UUID complaintId = jdbc.sql("select id from quality_complaints where lot_id = ?").param(lot)
                .query(UUID.class).single();
        mockMvc.perform(get("/lots/moderation").with(TestPrincipals.admin()))
                .andExpect(content().string(containsString("Хліб був черствий")));
        mockMvc.perform(post("/lots/complaints/" + complaintId + "/review").with(TestPrincipals.admin()).with(csrf())
                        .param("confirmed", "true").param("comment", "Підтверджено"))
                .andExpect(flash().attribute("successMessage", "Скаргу підтверджено."));

        assertThat(jdbc.sql("select status from quality_complaints where id = ?").param(complaintId)
                .query(String.class).single()).isEqualTo("CONFIRMED");
    }

    @Test
    void complaint_OtherFund_ShouldNotSeeLot() throws Exception {
        UUID lot = lotRepository.save(LotTestData.lot(UUID.randomUUID(), LotStatus.CONFIRMED, Instant.now(), 1)).getId();

        mockMvc.perform(get("/lots/" + lot).with(TestPrincipals.coordinator(TestProfiles.FUND_B)))
                .andExpect(status().isForbidden());
    }

    @Test
    @AsDonorA
    void statistics_Donor_ShouldRenderMetrics() throws Exception {
        mockMvc.perform(get("/lots/statistics"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/statistics"))
                .andExpect(content().string(containsString("Усього лотів")));
    }

    @Test
    void statistics_AdminForDonor_ShouldRenderMetricsOfThatDonor() throws Exception {
        mockMvc.perform(get("/lots/statistics").with(TestPrincipals.admin()).param("donorOrgId",
                        TestProfiles.DONOR_A.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Усього лотів")));
        mockMvc.perform(get("/lots/statistics").with(TestPrincipals.admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Вкажіть донора")));
    }

    @Test
    void organizations_AdminCreatesVerifiesAndEdits() throws Exception {
        var admin = TestPrincipals.admin();
        String taxId = String.valueOf(10_000_000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(89_999_999));

        mockMvc.perform(get("/organizations").with(admin))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/organizations"));
        String location = mockMvc.perform(post("/organizations").with(admin).with(csrf())
                        .param("name", "Пекарня Тест").param("type", "DONOR").param("taxId", taxId)
                        .param("contactPhone", "+380441112233").param("city", "Київ")
                        .param("street", "Хлібна").param("building", "1"))
                .andExpect(status().is3xxRedirection())
                .andReturn().getResponse().getRedirectedUrl();
        mockMvc.perform(get(location).with(admin))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/organization-details"))
                .andExpect(content().string(containsString("Не верифіковано")))
                .andExpect(content().string(containsString("Верифікувати")));
        mockMvc.perform(post(location + "/verification").with(admin).with(csrf()).param("verified", "true"))
                .andExpect(redirectedUrl(location))
                .andExpect(flash().attribute("successMessage", "Організацію верифіковано."));
        mockMvc.perform(post(location).with(admin).with(csrf())
                        .param("name", "Пекарня Нова").param("type", "DONOR").param("taxId", taxId)
                        .param("contactPhone", "+380441112233").param("city", "Львів")
                        .param("street", "Хлібна").param("building", "1"))
                .andExpect(redirectedUrl(location));

        assertThat(jdbc.sql("select verified from organizations where tax_id = ?").param(taxId)
                .query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("select name from organizations where tax_id = ?").param(taxId)
                .query(String.class).single()).isEqualTo("Пекарня Нова");
    }

    @Test
    void organizations_DuplicateTaxId_ShouldStayOnFormWithError() throws Exception {
        mockMvc.perform(post("/organizations").with(TestPrincipals.admin()).with(csrf())
                        .param("name", "Дубль").param("type", "DONOR").param("taxId", "11111111")
                        .param("contactPhone", "+380441112233").param("city", "Київ")
                        .param("street", "Хлібна").param("building", "1"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/organizations").with(TestPrincipals.admin()).with(csrf())
                        .param("name", "Дубль 2").param("type", "DONOR").param("taxId", "11111111")
                        .param("contactPhone", "+380441112233").param("city", "Київ")
                        .param("street", "Хлібна").param("building", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/organizations"))
                .andExpect(model().attributeHasErrors("form"));
    }

    @Test
    void organizations_Donor_ShouldBeRedirectedToOwnAndCannotOpenOthers() throws Exception {
        var donor = TestPrincipals.donor(TestProfiles.DONOR_A);

        mockMvc.perform(get("/organizations").with(donor))
                .andExpect(redirectedUrl("/organizations/" + TestProfiles.DONOR_A));
        mockMvc.perform(get("/organizations/" + TestProfiles.DONOR_A).with(donor))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("Редагування"))));
        mockMvc.perform(get("/organizations/" + TestProfiles.FUND_A).with(donor))
                .andExpect(status().isForbidden());
    }

    private UUID createDraft() throws Exception {
        String title = uniqueTitle();
        mockMvc.perform(form("/lots", title).with(csrf())).andExpect(status().is3xxRedirection());
        return jdbc.sql("select id from food_lots where title = ?").param(title).query(UUID.class).single();
    }

    private UUID createDraftAsDonorA() throws Exception {
        String title = uniqueTitle();
        mockMvc.perform(form("/lots", title).with(TestPrincipals.donor(TestProfiles.DONOR_A)).with(csrf()))
                .andExpect(status().is3xxRedirection());
        return jdbc.sql("select id from food_lots where title = ?").param(title).query(UUID.class).single();
    }

    private UUID pending() {
        return lotRepository.save(LotTestData.lot(TestProfiles.DONOR_A, LotStatus.PENDING_MODERATION, Instant.now(), 1))
                .getId();
    }

    private MockHttpServletRequestBuilder form(String url, String title) {
        return form(url, title, "Хліб");
    }

    private MockHttpServletRequestBuilder form(String url, String title, String itemName) {
        return formWithoutCoordinates(url, title, itemName)
                .param("pickupLatitude", "50.45").param("pickupLongitude", "30.52");
    }

    private MockHttpServletRequestBuilder formWithoutCoordinates(String url, String title, String itemName) {
        return post(url)
                .param("title", title)
                .param("category", "BAKERY")
                .param("items[0].name", itemName)
                .param("items[0].quantity", "5")
                .param("items[0].unit", "KG")
                .param("totalWeightKg", "5")
                .param("storageCondition", "ROOM")
                .param("pickupAddress", "Київ, вул. Хлібна, 1")
                .param("pickupFrom", from(2).toString())
                .param("pickupTo", from(4).toString());
    }

    private LocalDateTime from(int hours) {
        return LocalDateTime.now(ZoneId.of("Europe/Kyiv")).plus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.MINUTES);
    }

    private String uniqueTitle() {
        return "Лот " + UUID.randomUUID();
    }

    private long countByTitle(String title) {
        return jdbc.sql("select count(*) from food_lots where title = ?").param(title).query(Long.class).single();
    }

    private String statusOf(UUID id) {
        return jdbc.sql("select status from food_lots where id = ?").param(id).query(String.class).single();
    }
}

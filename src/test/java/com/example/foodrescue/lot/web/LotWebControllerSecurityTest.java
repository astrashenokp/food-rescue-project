package com.example.foodrescue.lot.web;

import com.example.foodrescue.infrastructure.config.JacksonConfig;
import com.example.foodrescue.security.jwt.JwtService;
import com.example.foodrescue.security.jwt.JwtValidatorService;
import com.example.foodrescue.security.error.ProblemDetailAccessDeniedHandler;
import com.example.foodrescue.security.error.ProblemDetailAuthenticationEntryPoint;
import com.example.foodrescue.security.config.SecurityConfig;
import com.example.foodrescue.infrastructure.config.WebConfig;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.StatusHistoryRecorder;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.lot.QualityComplaintService;
import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.StorageCondition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.mockito.Mockito.verifyNoInteractions;

@WebMvcTest(LotWebController.class)
@Import({
        SecurityConfig.class,
        WebConfig.class,
        JacksonConfig.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class
})
class LotWebControllerSecurityTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private LotService lotService;

    @MockitoBean
    private QualityComplaintService complaintService;

    @MockitoBean
    private StatusHistoryRecorder historyRecorder;

    @MockitoBean
    private CurrentUser currentUser;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private JwtValidatorService jwtValidatorService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/lots")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    @WithMockUser(roles = "VOLUNTEER")
    void volunteerCannotOpenCreateForm() throws Exception {
        mvc.perform(get("/lots/new")).andExpect(status().isForbidden());
        verifyNoInteractions(lotService);
    }

    @Test
    @WithMockUser(roles = "VOLUNTEER")
    void volunteerCannotSubmitInvalidCreateForm() throws Exception {
        mvc.perform(post("/lots").with(csrf()).param("title", ""))
                .andExpect(status().isForbidden());
        verifyNoInteractions(lotService);
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void postWithoutCsrfIsForbidden() throws Exception {
        mvc.perform(post("/lots").param("title", "abc")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void invalidFormStaysOnForm() throws Exception {
        mvc.perform(post("/lots").with(csrf()).param("title", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/create-form"));
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void validFormRedirectsToCreatedLot() throws Exception {
        UUID id = UUID.randomUUID();
        when(lotService.create(any())).thenReturn(new LotResponse(id, UUID.randomUUID(), "Bread", FoodCategory.BAKERY,
                List.of(), BigDecimal.ONE, StorageCondition.ROOM, "Kyiv", Instant.now(), Instant.now(),
                LotStatus.DRAFT, Instant.now(), null, null, null, null, null));
        mvc.perform(post("/lots").with(csrf())
                        .param("title", "Bread")
                        .param("category", "BAKERY")
                        .param("items[0].name", "Bread")
                        .param("items[0].quantity", "5")
                        .param("items[0].unit", "KG")
                        .param("totalWeightKg", "5")
                        .param("storageCondition", "ROOM")
                        .param("pickupAddress", "Kyiv")
                        .param("pickupFrom", "2030-01-01T10:00")
                        .param("pickupTo", "2030-01-01T12:00"))
                .andExpect(redirectedUrl("/lots/" + id));
    }
}

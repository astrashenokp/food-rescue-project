package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.StatusHistoryRecorder;
import com.example.foodrescue.infrastructure.config.JacksonConfig;
import com.example.foodrescue.infrastructure.config.WebConfig;
import com.example.foodrescue.lot.DonorStatisticsService;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.lot.QualityComplaintService;
import com.example.foodrescue.organization.OrganizationService;
import com.example.foodrescue.security.config.SecurityConfig;
import com.example.foodrescue.security.error.ProblemDetailAccessDeniedHandler;
import com.example.foodrescue.security.error.ProblemDetailAuthenticationEntryPoint;
import com.example.foodrescue.security.jwt.JwtService;
import com.example.foodrescue.security.jwt.JwtValidatorService;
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

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({LotModerationWebController.class, LotStatisticsWebController.class, OrganizationWebController.class})
@Import({
        SecurityConfig.class,
        WebConfig.class,
        JacksonConfig.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class
})
class LotWebAccessTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private LotService lotService;

    @MockitoBean
    private QualityComplaintService complaintService;

    @MockitoBean
    private DonorStatisticsService statisticsService;

    @MockitoBean
    private OrganizationService organizationService;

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
    @WithMockUser(roles = "ADMIN")
    void moderation_Admin_ShouldShowQueue() throws Exception {
        when(lotService.findAll(any(), any(), any())).thenReturn(List.of());
        when(complaintService.findAll()).thenReturn(List.of());

        mvc.perform(get("/lots/moderation")).andExpect(status().isOk()).andExpect(view().name("lot/moderation"));
    }

    @Test
    @WithMockUser(roles = {"DONOR", "VOLUNTEER", "COORDINATOR"})
    void moderation_NotAdmin_ShouldBeForbidden() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(get("/lots/moderation")).andExpect(status().isForbidden());
        mvc.perform(post("/lots/" + id + "/approval").with(csrf()).param("approved", "true"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/lots/complaints/" + id + "/review").with(csrf()).param("confirmed", "true"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(lotService, complaintService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void approval_Admin_ShouldCallServiceAndRedirectWithMessage() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(post("/lots/" + id + "/approval").with(csrf()).param("approved", "false")
                        .param("comment", "Потрібні уточнення"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/lots/moderation"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(lotService).approve(any(), any());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void approval_WithoutCsrf_ShouldBeForbidden() throws Exception {
        mvc.perform(post("/lots/" + UUID.randomUUID() + "/approval").param("approved", "true"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(lotService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void approval_TooLongComment_ShouldShowErrorWithoutCallingService() throws Exception {
        mvc.perform(post("/lots/" + UUID.randomUUID() + "/approval").with(csrf()).param("approved", "true")
                        .param("comment", "x".repeat(301)))
                .andExpect(redirectedUrl("/lots/moderation"))
                .andExpect(flash().attributeExists("errorMessage"));

        verifyNoInteractions(lotService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void moderation_InvalidDecisions_ShouldRedirectWithoutCallingService() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/lots/" + id + "/approval").with(csrf()))
                .andExpect(redirectedUrl("/lots/moderation"))
                .andExpect(flash().attributeExists("errorMessage"));
        mvc.perform(post("/lots/complaints/" + id + "/review").with(csrf())
                        .param("confirmed", "true").param("comment", "x".repeat(301)))
                .andExpect(redirectedUrl("/lots/moderation"))
                .andExpect(flash().attributeExists("errorMessage"));
        verifyNoInteractions(lotService, complaintService);
    }

    @Test
    @WithMockUser(roles = "VOLUNTEER")
    void statistics_Volunteer_ShouldBeForbidden() throws Exception {
        mvc.perform(get("/lots/statistics")).andExpect(status().isForbidden());

        verifyNoInteractions(statisticsService);
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void statistics_Donor_ShouldShowOwnStatistics() throws Exception {
        when(complaintService.findAll()).thenReturn(List.of());

        mvc.perform(get("/lots/statistics")).andExpect(status().isOk()).andExpect(view().name("lot/statistics"));

        verify(statisticsService).getOwn();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void statistics_AdminWithMalformedDonorId_ShouldShowErrorMessage() throws Exception {
        when(currentUser.hasRole("ADMIN")).thenReturn(true);
        when(complaintService.findAll()).thenReturn(List.of());

        mvc.perform(get("/lots/statistics").param("donorOrgId", "not-a-uuid"))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/statistics"));

        verifyNoInteractions(statisticsService);
    }

    @Test
    @WithMockUser(roles = "VOLUNTEER")
    void organizations_Volunteer_ShouldBeForbidden() throws Exception {
        mvc.perform(get("/organizations")).andExpect(status().isForbidden());

        verifyNoInteractions(organizationService);
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void organizations_DonorCannotCreateOrVerify() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(post("/organizations").with(csrf()).param("name", "Нова")).andExpect(status().isForbidden());
        mvc.perform(post("/organizations/" + id + "/verification").with(csrf()).param("verified", "true"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(organizationService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void organizations_AdminCreateWithInvalidForm_ShouldStayOnForm() throws Exception {
        when(organizationService.findAll()).thenReturn(List.of());

        mvc.perform(post("/organizations").with(csrf()).param("name", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("lot/organizations"));

        verify(organizationService).findAll();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void verification_Admin_ShouldCallServiceAndRedirect() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(post("/organizations/" + id + "/verification").with(csrf()).param("verified", "true"))
                .andExpect(redirectedUrl("/organizations/" + id))
                .andExpect(flash().attributeExists("successMessage"));

        verify(organizationService).setVerified(id, true);
    }
}

package com.example.foodrescue.lot;

import com.example.foodrescue.infrastructure.config.JacksonConfig;
import com.example.foodrescue.infrastructure.error.GlobalExceptionHandler;
import com.example.foodrescue.infrastructure.error.UnexpectedErrorHandler;
import com.example.foodrescue.lot.api.LotController;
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
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LotController.class)
@Import({
        SecurityConfig.class,
        JacksonConfig.class,
        GlobalExceptionHandler.class,
        UnexpectedErrorHandler.class,
        ProblemDetailAuthenticationEntryPoint.class,
        ProblemDetailAccessDeniedHandler.class
})
class LotControllerUnexpectedErrorTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private LotService lotService;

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
    @WithMockUser(roles = "DONOR")
    void unexpectedFailureInService_ReturnsProblemJsonInsteadOfBareServerError() throws Exception {
        when(lotService.getById(any())).thenThrow(new IllegalStateException("db password leaked"));

        mvc.perform(get("/api/v1/lots/" + UUID.randomUUID()))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Внутрішня помилка сервера"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("leaked"))));
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void accessDeniedFromService_StillReturnsForbiddenNotServerError() throws Exception {
        when(lotService.getById(any())).thenThrow(new AccessDeniedException("denied"));

        mvc.perform(get("/api/v1/lots/" + UUID.randomUUID()))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void malformedId_StillReturnsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/lots/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "DONOR")
    void unknownPath_StillReturnsNotFound() throws Exception {
        mvc.perform(get("/api/v1/unknown-resource"))
                .andExpect(status().isNotFound());
    }
}

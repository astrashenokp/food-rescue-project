package com.example.foodrescue.common;

import com.example.foodrescue.infrastructure.error.UnexpectedErrorHandler;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UnexpectedErrorHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new UnexpectedErrorHandler())
                .build();
    }

    @Test
    void unexpectedException_ReturnsInternalProblemWithoutLeakingMessage() throws Exception {
        mockMvc.perform(get("/throw/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))))
                .andExpect(jsonPath("$.type").value("https://api.foodrescue.local/errors/internal"))
                .andExpect(jsonPath("$.title").value("Внутрішня помилка сервера"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.instance").value("/throw/unexpected"));
    }

    @Test
    void unexpectedException_IncludesTraceIdFromMdc() throws Exception {
        MDC.put("traceId", "trace-123");
        try {
            mockMvc.perform(get("/throw/unexpected"))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.traceId").value("trace-123"));
        } finally {
            MDC.remove("traceId");
        }
    }

    @Test
    void errorResponseException_KeepsItsOwnStatus() throws Exception {
        mockMvc.perform(get("/throw/status"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/throw/status"));
    }

    @Test
    void accessDenied_IsRethrownForSecurityToHandle() {
        assertThatThrownBy(() -> mockMvc.perform(get("/throw/denied")))
                .isInstanceOf(ServletException.class)
                .hasCauseInstanceOf(AccessDeniedException.class);
    }

    @RestController
    static class ThrowingController {

        @GetMapping("/throw/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret internal detail");
        }

        @GetMapping("/throw/status")
        void status() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Немає такого");
        }

        @GetMapping("/throw/denied")
        void denied() {
            throw new AccessDeniedException("no");
        }
    }
}

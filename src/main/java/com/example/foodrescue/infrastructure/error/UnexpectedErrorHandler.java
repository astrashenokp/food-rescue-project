package com.example.foodrescue.infrastructure.error;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(annotations = RestController.class)
@Order(Ordered.LOWEST_PRECEDENCE)
public class UnexpectedErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(UnexpectedErrorHandler.class);
    private static final String TYPE = "https://api.foodrescue.local/errors/internal";
    private static final String TRACE_ID_KEY = "traceId";

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handle(Exception ex, HttpServletRequest request) {
        if (ex instanceof AccessDeniedException denied) {
            throw denied;
        }
        if (ex instanceof AuthenticationException authentication) {
            throw authentication;
        }
        if (ex instanceof ErrorResponse errorResponse) {
            return ResponseEntity.status(errorResponse.getStatusCode()).body(withInstance(errorResponse.getBody(), request));
        }
        log.error("Неочікувана помилка під час {} {}", request.getMethod(), request.getRequestURI(), ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Сталася внутрішня помилка. Спробуйте пізніше або повідомте адміністратора");
        problem.setType(URI.create(TYPE));
        problem.setTitle("Внутрішня помилка сервера");
        problem.setInstance(URI.create(request.getRequestURI()));
        String traceId = MDC.get(TRACE_ID_KEY);
        if (traceId != null) {
            problem.setProperty(TRACE_ID_KEY, traceId);
        }
        return ResponseEntity.internalServerError().body(problem);
    }

    private ProblemDetail withInstance(ProblemDetail problem, HttpServletRequest request) {
        if (problem.getInstance() == null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        return problem;
    }
}

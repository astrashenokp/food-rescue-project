package com.example.foodrescue.infrastructure.error;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;

@ControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WebErrorAdvice {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object handleUploadTooLarge(HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(413);
        String detail = "Розмір завантаження перевищує дозволений ліміт. Виберіть менший файл.";
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith("/api/")) {
            ModelAndView view = new ModelAndView("error/413");
            view.setStatus(status);
            view.addObject("message", detail);
            return view;
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://api.foodrescue.local/errors/upload-too-large"));
        problem.setTitle("Файл завеликий");
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public Object handleNotFound(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains("text/html")) {
            ModelAndView view = new ModelAndView("error/404");
            view.setStatus(HttpStatus.NOT_FOUND);
            return view;
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ресурс не знайдено");
        problem.setTitle("Не знайдено");
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }
}

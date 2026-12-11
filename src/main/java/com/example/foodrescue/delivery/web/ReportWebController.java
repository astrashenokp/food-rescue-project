package com.example.foodrescue.delivery.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.BusinessRuleException;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.NotFoundException;
import com.example.foodrescue.delivery.DeliveryReportService;
import com.example.foodrescue.delivery.GenerateReportRequest;
import com.example.foodrescue.delivery.ReportType;
import com.example.foodrescue.delivery.http.ReportCsvResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/deliveries")
public class ReportWebController {
    private static final String PERIOD = "period";

    private final DeliveryReportService service;
    private final Clock clock;

    public ReportWebController(DeliveryReportService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    public String reports(@RequestParam(required = false) String period, Model model) {
        String current = currentPeriod();
        String selected = period == null ? current : period;
        model.addAttribute(PERIOD, selected);
        model.addAttribute("maxPeriod", current);
        model.addAttribute("preview", current.equals(selected));
        try {
            model.addAttribute("reports", current.equals(selected)
                    ? service.previewReports(selected) : service.findReports(selected));
            model.addAttribute("validPeriod", true);
        } catch (BusinessRuleException ex) {
            model.addAttribute(ERROR, ex.getMessage());
            model.addAttribute("reports", List.of());
            model.addAttribute("validPeriod", false);
        }
        return "delivery/reports";
    }

    @GetMapping("/reports/preview")
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    public String preview(@RequestParam String period, @RequestParam ReportType type,
                          @RequestParam UUID organizationId, Model model, RedirectAttributes redirect) {
        if (!currentPeriod().equals(period)) {
            redirect.addAttribute(PERIOD, period);
            return "redirect:/deliveries/reports";
        }
        model.addAttribute("report", service.previewReport(period, type, organizationId));
        return "delivery/report-details";
    }

    private String currentPeriod() {
        return YearMonth.now(clock.withZone(ZoneOffset.UTC)).toString();
    }

    @GetMapping("/reports/{id}")
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    public String details(@PathVariable UUID id, Model model) {
        model.addAttribute("report", service.getReport(id));
        return "delivery/report-details";
    }

    @GetMapping("/reports/{id}/csv")
    @PreAuthorize("hasAnyRole('DONOR','COORDINATOR','ADMIN')")
    public ResponseEntity<byte[]> csv(@PathVariable UUID id) {
        return ReportCsvResponse.of(id, service.exportCsv(id));
    }

    @PostMapping("/reports/generate")
    @PreAuthorize("hasRole('ADMIN')")
    public String generate(
            @Valid @ModelAttribute("generationForm") GenerateReportRequest form,
            BindingResult errors,
            RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                var result = service.generate(form.period());
                switch (result.status()) {
                    case "COMPLETED" -> redirect.addFlashAttribute(SUCCESS, "Місячні звіти сформовано.");
                    case "FAILED", "STOPPED", "ABANDONED", "UNKNOWN" ->
                            redirect.addFlashAttribute(ERROR, "Формування звітів не завершено. Перевірте стан завдання.");
                    default -> redirect.addFlashAttribute(SUCCESS, "Формування звітів запущено.");
                }
            } catch (ForbiddenActionException | NotFoundException ex) {
                throw ex;
            } catch (BusinessException ex) {
                redirect.addFlashAttribute(ERROR, ex.getMessage());
            }
        } else {
            redirect.addFlashAttribute(ERROR, "Оберіть коректний місяць для звіту.");
        }
        redirect.addAttribute(PERIOD, form.period());
        return "redirect:/deliveries/reports";
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasAnyRole('COORDINATOR','ADMIN')")
    public String statistics(Model model) {
        model.addAttribute("statistics", service.fundStatistics());
        return "delivery/statistics";
    }
}

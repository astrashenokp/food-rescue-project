package com.example.foodrescue.delivery.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.delivery.DeliveryReportService;
import com.example.foodrescue.delivery.GenerateReportRequest;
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
import java.util.UUID;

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
        if (period == null)
            period = YearMonth.now(clock.withZone(ZoneOffset.UTC)).minusMonths(1).toString();
        if (!model.containsAttribute("generationForm"))
            model.addAttribute("generationForm", new GenerateReportRequest(period));
        model.addAttribute(PERIOD, period);
        model.addAttribute("reports", service.findReports(period));
        return "delivery/reports";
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
            Model model,
            RedirectAttributes redirect) {
        if (!errors.hasErrors()) {
            try {
                var result = service.generate(form.period());
                redirect.addFlashAttribute(SUCCESS, "Batch: " + result.status());
            } catch (BusinessException ex) {
                errors.reject("business", ex.getMessage());
            }
        }
        if (errors.hasErrors()) {
            model.addAttribute(PERIOD, form.period());
            model.addAttribute("reports", java.util.List.of());
            return "delivery/reports";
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

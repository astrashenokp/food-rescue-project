package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.lot.DonorStatistics;
import com.example.foodrescue.lot.DonorStatisticsService;
import com.example.foodrescue.lot.QualityComplaintService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.UUID;

@Controller
@RequestMapping("/lots/statistics")
@PreAuthorize("hasAnyRole('DONOR', 'ADMIN')")
public class LotStatisticsWebController {

    private final DonorStatisticsService statisticsService;
    private final QualityComplaintService complaintService;

    public LotStatisticsWebController(DonorStatisticsService statisticsService,
                                      QualityComplaintService complaintService) {
        this.statisticsService = statisticsService;
        this.complaintService = complaintService;
    }

    @GetMapping
    public String statistics(@RequestParam(required = false) String donorOrgId,
                             Authentication authentication, Model model) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        model.addAttribute("admin", admin);
        model.addAttribute("complaints", complaintService.findAll());
        try {
            DonorStatistics statistics = admin ? adminStatistics(donorOrgId, model) : statisticsService.getOwn();
            model.addAttribute("statistics", statistics);
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            model.addAttribute("errorMessage", ex.getMessage());
        }
        return "lot/statistics";
    }

    private DonorStatistics adminStatistics(String donorOrgId, Model model) {
        if (donorOrgId == null || donorOrgId.isBlank()) {
            return null;
        }
        try {
            UUID id = UUID.fromString(donorOrgId.trim());
            model.addAttribute("donorOrgId", id);
            return statisticsService.getFor(id);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", "Некоректний ідентифікатор донора.");
            return null;
        }
    }
}

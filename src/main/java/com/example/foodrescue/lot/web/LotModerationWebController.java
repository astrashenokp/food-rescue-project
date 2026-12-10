package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.*;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/lots")
@PreAuthorize("hasRole('ADMIN')")
public class LotModerationWebController {

    private static final String REDIRECT = "redirect:/lots/moderation";

    private final LotService lotService;
    private final QualityComplaintService complaintService;

    public LotModerationWebController(LotService lotService, QualityComplaintService complaintService) {
        this.lotService = lotService;
        this.complaintService = complaintService;
    }

    @GetMapping("/moderation")
    public String moderation(Model model) {
        List<QualityComplaintResponse> pending = complaintService.findAll().stream()
                .filter(complaint -> complaint.status() == ComplaintStatus.NEW)
                .toList();
        model.addAttribute("lots", lotService.findAll(LotStatus.PENDING_MODERATION, null, null));
        model.addAttribute("complaints", pending);
        return "lot/moderation";
    }

    @PostMapping("/{id}/approval")
    public String decide(@PathVariable UUID id,
                         @Valid @ModelAttribute ApprovalRequest request, BindingResult bindingResult,
                         RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            showValidationError(bindingResult, redirectAttributes);
            return REDIRECT;
        }
        try {
            lotService.approve(id, new ApprovalRequest(request.approved(), blankToNull(request.comment())));
            redirectAttributes.addFlashAttribute(SUCCESS,
                    request.approved() ? "Лот опубліковано." : "Лот повернуто донору як чернетку.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT;
    }

    @PostMapping("/complaints/{complaintId}/review")
    public String reviewComplaint(@PathVariable UUID complaintId,
                                  @Valid @ModelAttribute ComplaintReviewRequest request, BindingResult bindingResult,
                                  RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            showValidationError(bindingResult, redirectAttributes);
            return REDIRECT;
        }
        try {
            complaintService.review(complaintId,
                    new ComplaintReviewRequest(request.confirmed(), blankToNull(request.comment())));
            redirectAttributes.addFlashAttribute(SUCCESS,
                    request.confirmed() ? "Скаргу підтверджено." : "Скаргу відхилено.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT;
    }

    private void showValidationError(BindingResult result, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(ERROR, result.getAllErrors().getFirst().getDefaultMessage());
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

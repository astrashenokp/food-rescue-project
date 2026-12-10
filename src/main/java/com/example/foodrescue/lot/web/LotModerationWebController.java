package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.lot.ApprovalRequest;
import com.example.foodrescue.lot.ComplaintReviewRequest;
import com.example.foodrescue.lot.ComplaintStatus;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.lot.QualityComplaintResponse;
import com.example.foodrescue.lot.QualityComplaintService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private static final int MAX_COMMENT = 300;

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
                         @RequestParam boolean approved,
                         @RequestParam(required = false) String comment,
                         RedirectAttributes redirectAttributes) {
        if (comment != null && comment.length() > MAX_COMMENT) {
            redirectAttributes.addFlashAttribute(ERROR, "Коментар має містити до 300 символів.");
            return REDIRECT;
        }
        try {
            lotService.approve(id, new ApprovalRequest(approved, blankToNull(comment)));
            redirectAttributes.addFlashAttribute(SUCCESS,
                    approved ? "Лот опубліковано." : "Лот повернуто донору як чернетку.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT;
    }

    @PostMapping("/complaints/{complaintId}/review")
    public String reviewComplaint(@PathVariable UUID complaintId,
                                  @RequestParam boolean confirmed,
                                  @RequestParam(required = false) String comment,
                                  RedirectAttributes redirectAttributes) {
        if (comment != null && comment.length() > MAX_COMMENT) {
            redirectAttributes.addFlashAttribute(ERROR, "Коментар має містити до 300 символів.");
            return REDIRECT;
        }
        try {
            complaintService.review(complaintId, new ComplaintReviewRequest(confirmed, blankToNull(comment)));
            redirectAttributes.addFlashAttribute(SUCCESS,
                    confirmed ? "Скаргу підтверджено." : "Скаргу відхилено.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

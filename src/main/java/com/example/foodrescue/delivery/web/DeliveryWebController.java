package com.example.foodrescue.delivery.web;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.ConfirmationRequest;
import com.example.foodrescue.delivery.DeliveryRequest;
import com.example.foodrescue.delivery.DeliveryService;
import com.example.foodrescue.delivery.PickupRequest;
import com.example.foodrescue.delivery.StatusHistoryResponse;
import com.example.foodrescue.security.UserDirectory;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/deliveries")
public class DeliveryWebController {
    private static final String DETAILS_VIEW = "delivery/details";
    private static final String BUSINESS_ERROR = "business";
    private static final String REDIRECT_DELIVERIES = "redirect:/deliveries/";

    private final DeliveryService deliveryService;
    private final CurrentUser currentUser;
    private final UserDirectory users;

    public DeliveryWebController(DeliveryService deliveryService, CurrentUser currentUser, UserDirectory users) {
        this.deliveryService = deliveryService;
        this.currentUser = currentUser;
        this.users = users;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    public String list(Model model) {
        model.addAttribute("reservedLots", deliveryService.getReservedLots());
        model.addAttribute("deliveries", deliveryService.getDeliveries());
        if (currentUser.hasRole("COORDINATOR")) {
            model.addAttribute("assignmentLots", deliveryService.getLotsForAssignment());
            model.addAttribute("points", deliveryService.getDestinationPoints());
        }
        return "delivery/deliveries";
    }

    @PostMapping("/{lotId}/destination")
    @PreAuthorize("hasRole('COORDINATOR')")
    public String assignDestination(@PathVariable UUID lotId, @RequestParam UUID destinationPointId,
                                    RedirectAttributes redirectAttributes) {
        try {
            deliveryService.assignDestination(lotId, new DeliveryRequest(destinationPointId));
            redirectAttributes.addFlashAttribute(SUCCESS, "Пункт призначено. Лот доступний для волонтерів, які відповідають умовам резервування.");
        } catch (ForbiddenActionException | NotFoundException ex) {
            throw ex;
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return "redirect:/deliveries";
    }

    @PostMapping("/{lotId}/destination/release")
    @PreAuthorize("hasRole('COORDINATOR')")
    public String releaseDestination(@PathVariable UUID lotId, RedirectAttributes redirectAttributes) {
        try {
            deliveryService.releaseDestination(lotId);
            redirectAttributes.addFlashAttribute(SUCCESS, "Призначення знято.");
        } catch (ForbiddenActionException | NotFoundException ex) {
            throw ex;
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return "redirect:/deliveries";
    }

    @GetMapping("/{lotId}")
    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    public String details(@PathVariable UUID lotId, Model model) {
        addDetails(model, lotId);
        return DETAILS_VIEW;
    }

    @GetMapping("/{lotId}/confirmation-code")
    @PreAuthorize("hasRole('VOLUNTEER')")
    public String showConfirmationCode(
            @PathVariable UUID lotId, Model model, jakarta.servlet.http.HttpServletResponse response) {
        var code = deliveryService.getConfirmationCode(lotId);
        addDetails(model, lotId);
        model.addAttribute("recipientCode", code.confirmationCode());
        response.setHeader("Cache-Control", "no-store");
        return DETAILS_VIEW;
    }

    @PostMapping("/{lotId}/confirmation-code/reset")
    @PreAuthorize("hasRole('ADMIN')")
    public String resetConfirmationCode(@PathVariable UUID lotId, RedirectAttributes redirectAttributes) {
        try {
            deliveryService.resetConfirmationCode(lotId);
            redirectAttributes.addFlashAttribute(SUCCESS, "Код перевипущено.");
        } catch (ForbiddenActionException | NotFoundException ex) {
            throw ex;
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return REDIRECT_DELIVERIES + lotId;
    }

    @PostMapping("/{lotId}/pickup")
    @PreAuthorize("hasRole('DONOR')")
    public String pickup(
            @PathVariable UUID lotId,
            @Valid @ModelAttribute("pickupForm") PickupRequest form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.pickup(lotId, form);
            } catch (ForbiddenActionException ex) {
                throw ex;
            } catch (BusinessException ex) {
                errors.reject(BUSINESS_ERROR, ex.getMessage());
            }
        }
        if (errors.hasErrors()) {
            addDetails(model, lotId);
            return DETAILS_VIEW;
        }
        redirectAttributes.addFlashAttribute(SUCCESS, "Отримання лоту зафіксовано.");
        return REDIRECT_DELIVERIES + lotId;
    }

    @PostMapping("/{lotId}/deliver")
    @PreAuthorize("hasRole('VOLUNTEER')")
    public String deliver(
            @PathVariable UUID lotId,
            @Valid @ModelAttribute("deliverForm") DeliveryRequest form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.deliver(lotId, form);
            } catch (ForbiddenActionException ex) {
                throw ex;
            } catch (BusinessException ex) {
                errors.reject(BUSINESS_ERROR, ex.getMessage());
            }
        }
        if (errors.hasErrors()) {
            addDetails(model, lotId);
            return DETAILS_VIEW;
        }
        redirectAttributes.addFlashAttribute(
                SUCCESS, "Передачу в пункт призначення зафіксовано.");
        return REDIRECT_DELIVERIES + lotId;
    }

    @PostMapping("/{lotId}/confirm")
    @PreAuthorize("hasRole('COORDINATOR')")
    public String confirm(
            @PathVariable UUID lotId,
            @Valid @ModelAttribute("confirmationForm") ConfirmationRequest form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.confirm(lotId, form);
            } catch (ForbiddenActionException ex) {
                throw ex;
            } catch (BusinessException ex) {
                errors.reject(BUSINESS_ERROR, ex.getMessage());
            }
        }
        if (errors.hasErrors()) {
            addDetails(model, lotId);
            return DETAILS_VIEW;
        }
        redirectAttributes.addFlashAttribute(SUCCESS, "Результат підтвердження збережено.");
        return REDIRECT_DELIVERIES + lotId;
    }

    private void addDetails(Model model, UUID lotId) {
        LotResponse lot = deliveryService.getLotOverview(lotId);
        model.addAttribute("lot", lot);
        var history = deliveryService.getHistory(lotId);
        model.addAttribute("history", history);
        model.addAttribute("historyAuthors", users.authorLabels(
                history.stream().map(StatusHistoryResponse::changedByUserId).toList(), currentUser.userId()));
        UUID destinationId = lot.destinationPointId();
        if (lot.status() == LotStatus.PICKED_UP
                || lot.status() == LotStatus.DELIVERED
                || lot.status() == LotStatus.CONFIRMED
                || lot.status() == LotStatus.DISPUTED
                || lot.status() == LotStatus.FAILED) {
            var delivery = deliveryService.getDelivery(lotId);
            model.addAttribute("delivery", delivery);
            if (destinationId == null) {
                destinationId = delivery.destinationPointId();
            }
        }
        if (destinationId != null) {
            model.addAttribute("assignedPoint", deliveryService.getAssignedDestination(lotId));
        }
        if (!model.containsAttribute("pickupForm")) {
            model.addAttribute("pickupForm", new PickupRequest(null));
        }
        if (!model.containsAttribute("deliverForm")) {
            model.addAttribute("deliverForm", new DeliveryRequest(destinationId));
        }
        if (!model.containsAttribute("confirmationForm")) {
            model.addAttribute("confirmationForm", new ConfirmationRequest("", null));
        }
    }
}

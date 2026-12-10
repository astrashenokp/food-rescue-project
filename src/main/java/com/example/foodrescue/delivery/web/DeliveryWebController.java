package com.example.foodrescue.delivery.web;

import com.example.foodrescue.common.*;
import com.example.foodrescue.delivery.ConfirmationRequest;
import com.example.foodrescue.delivery.DeliveryRequest;
import com.example.foodrescue.delivery.DeliveryService;
import com.example.foodrescue.delivery.PickupRequest;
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
    private static final String SUCCESS_MESSAGE = SUCCESS;
    private static final String REDIRECT_DELIVERIES = "redirect:/deliveries/";

    private final DeliveryService deliveryService;
    private final CurrentUser currentUser;

    public DeliveryWebController(DeliveryService deliveryService, CurrentUser currentUser) {
        this.deliveryService = deliveryService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('DONOR', 'VOLUNTEER', 'COORDINATOR', 'ADMIN')")
    public String list(Model model) {
        model.addAttribute("reservedLots", deliveryService.getReservedLots());
        model.addAttribute("deliveries", deliveryService.getDeliveries());
        return "delivery/deliveries";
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
            redirectAttributes.addFlashAttribute(SUCCESS_MESSAGE, "Код перевипущено.");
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
        redirectAttributes.addFlashAttribute(SUCCESS_MESSAGE, "Отримання лоту зафіксовано.");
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
                SUCCESS_MESSAGE, "Передачу в пункт призначення зафіксовано.");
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
        redirectAttributes.addFlashAttribute(SUCCESS_MESSAGE, "Результат підтвердження збережено.");
        return REDIRECT_DELIVERIES + lotId;
    }

    private void addDetails(Model model, UUID lotId) {
        LotResponse lot = deliveryService.getLotOverview(lotId);
        model.addAttribute("lot", lot);
        model.addAttribute("history", deliveryService.getHistory(lotId));
        boolean volunteer = currentUser.hasRole("VOLUNTEER");
        model.addAttribute(
                "points", volunteer ? deliveryService.getDestinationPoints() : java.util.List.of());
        if (lot.status() == LotStatus.PICKED_UP
                || lot.status() == LotStatus.DELIVERED
                || lot.status() == LotStatus.CONFIRMED
                || lot.status() == LotStatus.DISPUTED
                || lot.status() == LotStatus.FAILED) {
            model.addAttribute("delivery", deliveryService.getDelivery(lotId));
        }
        if (!model.containsAttribute("pickupForm")) {
            model.addAttribute("pickupForm", new PickupRequest(null));
        }
        if (!model.containsAttribute("deliverForm")) {
            model.addAttribute("deliverForm", new DeliveryRequest(null));
        }
        if (!model.containsAttribute("confirmationForm")) {
            model.addAttribute("confirmationForm", new ConfirmationRequest("", null));
        }
    }
}

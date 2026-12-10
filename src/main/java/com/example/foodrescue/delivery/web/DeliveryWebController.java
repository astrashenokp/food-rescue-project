package com.example.foodrescue.delivery.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.ForbiddenActionException;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.delivery.ConfirmationRequest;
import com.example.foodrescue.delivery.DeliveryRequest;
import com.example.foodrescue.delivery.DeliveryService;
import com.example.foodrescue.delivery.PickupRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/deliveries")
public class DeliveryWebController {
    private static final String DETAILS_VIEW = "delivery/details";
    private static final String BUSINESS_ERROR = "business";
    private static final String SUCCESS_MESSAGE = SUCCESS;
    private static final String REDIRECT_DELIVERIES = "redirect:/deliveries/";

    private final DeliveryService deliveryService;

    public DeliveryWebController(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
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
    @PreAuthorize("hasRole('COORDINATOR')")
    public String showConfirmationCode(
            @PathVariable UUID lotId, Model model, jakarta.servlet.http.HttpServletResponse response) {
        var code = deliveryService.getConfirmationCode(lotId);
        addDetails(model, lotId);
        model.addAttribute("recipientCode", code.confirmationCode());
        response.setHeader("Cache-Control", "no-store");
        return DETAILS_VIEW;
    }

    @PostMapping("/{lotId}/pickup")
    @PreAuthorize("hasRole('DONOR')")
    public String pickup(
            @PathVariable UUID lotId,
            @Valid @ModelAttribute("pickupForm") PickupForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.pickup(lotId, new PickupRequest(form.actualWeightKg()));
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
            @Valid @ModelAttribute("deliverForm") DeliverForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.deliver(lotId, new DeliveryRequest(form.destinationPointId()));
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
            @Valid @ModelAttribute("confirmationForm") ConfirmationForm form,
            BindingResult errors,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (!errors.hasErrors()) {
            try {
                deliveryService.confirm(
                        lotId, new ConfirmationRequest(form.confirmationCode(), form.receivedWeightKg()));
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
        var auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                        .getAuthentication();
        boolean volunteer =
                auth != null
                        && auth.getAuthorities().stream()
                        .anyMatch(a -> a.getAuthority().equals("ROLE_VOLUNTEER"));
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
            model.addAttribute("pickupForm", new PickupForm(null));
        }
        if (!model.containsAttribute("deliverForm")) {
            model.addAttribute("deliverForm", new DeliverForm(null));
        }
        if (!model.containsAttribute("confirmationForm")) {
            model.addAttribute("confirmationForm", new ConfirmationForm("", null));
        }
    }
}

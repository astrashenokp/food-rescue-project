package com.example.foodrescue.volunteer.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.volunteer.VolunteerService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/reservations")
@PreAuthorize("hasRole('VOLUNTEER')")
public class ReservationWebController {

    private static final String RESERVATIONS_VIEW = "volunteer/reservations";

    private final VolunteerService volunteerService;

    public ReservationWebController(VolunteerService volunteerService) {
        this.volunteerService = volunteerService;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("form", new ReservationForm(null));
        addPageData(model);
        return RESERVATIONS_VIEW;
    }

    @PostMapping
    public String reserve(
            @Valid @ModelAttribute("form") ReservationForm form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            addPageData(model);
            return RESERVATIONS_VIEW;
        }
        try {
            volunteerService.reserve(form.lotId());
        } catch (BusinessException ex) {
            bindingResult.reject("business", ex.getMessage());
        } catch (ObjectOptimisticLockingFailureException ex) {
            bindingResult.reject("conflict", "Лот щойно змінився. Оновіть вибір і спробуйте ще раз.");
        }
        if (bindingResult.hasErrors()) {
            addPageData(model);
            return RESERVATIONS_VIEW;
        }
        redirectAttributes.addFlashAttribute(SUCCESS, "Лот зарезервовано.");
        return "redirect:/reservations";
    }

    @PostMapping("/{lotId}/cancel")
    public String cancel(@PathVariable UUID lotId, RedirectAttributes redirect) {
        try {
            volunteerService.cancelReservation(lotId);
            redirect.addFlashAttribute(SUCCESS, "Резерв скасовано.");
        } catch (BusinessException ex) {
            redirect.addFlashAttribute(ERROR, ex.getMessage());
        } catch (ObjectOptimisticLockingFailureException ex) {
            redirect.addFlashAttribute(ERROR, "Лот щойно змінився. Спробуйте ще раз.");
        }
        return "redirect:/reservations";
    }

    private void addPageData(Model model) {
        model.addAttribute("reservations", volunteerService.getReservations());
        model.addAttribute("lots", volunteerService.searchAvailableLots());
    }
}

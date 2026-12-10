package com.example.foodrescue.volunteer.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.delivery.DeliveryService;
import com.example.foodrescue.volunteer.PreferredPointResponse;
import com.example.foodrescue.volunteer.TransportType;
import com.example.foodrescue.volunteer.VolunteerResponse;
import com.example.foodrescue.volunteer.VolunteerService;
import com.example.foodrescue.volunteer.VolunteerSettings;
import jakarta.validation.Valid;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/volunteer/profile")
@PreAuthorize("hasRole('VOLUNTEER')")
class VolunteerProfileWebController {
    private static final String PROFILE_CHANGED = "Профіль щойно змінився. Спробуйте ще раз.";

    private static final String VIEW = "volunteer/profile";
    private static final String REDIRECT = "redirect:/volunteer/profile";

    private final VolunteerService volunteers;
    private final DeliveryService deliveries;
    private final Clock clock;

    VolunteerProfileWebController(VolunteerService volunteers, DeliveryService deliveries, Clock clock) {
        this.volunteers = volunteers;
        this.deliveries = deliveries;
        this.clock = clock;
    }

    @GetMapping
    String show(Model model) {
        VolunteerResponse profile = volunteers.getOwnProfile();
        model.addAttribute("settings", new VolunteerSettings(profile.transportType(), profile.activityZone(),
                profile.centerLatitude(), profile.centerLongitude(), profile.radiusKm()));
        addPageData(model, profile);
        return VIEW;
    }

    @PostMapping
    String update(@Valid @ModelAttribute("settings") VolunteerSettings settings, BindingResult errors,
                  Model model, RedirectAttributes redirect) {
        VolunteerResponse profile = volunteers.getOwnProfile();
        if (!errors.hasErrors()) {
            try {
                volunteers.updateSettings(profile.id(), settings);
                redirect.addFlashAttribute(SUCCESS, "Налаштування збережено.");
                return REDIRECT;
            } catch (ObjectOptimisticLockingFailureException ex) {
                errors.reject("conflict", PROFILE_CHANGED);
            }
        }
        addPageData(model, profile);
        return VIEW;
    }

    @PostMapping("/preferred-points")
    String addPoint(@RequestParam UUID pointId, RedirectAttributes redirect) {
        try {
            volunteers.addPreferredPoint(volunteers.getOwnProfile().id(), pointId);
            redirect.addFlashAttribute(SUCCESS, "Пункт додано.");
        } catch (BusinessException ex) {
            redirect.addFlashAttribute(ERROR, ex.getMessage());
        } catch (ObjectOptimisticLockingFailureException ex) {
            redirect.addFlashAttribute(ERROR, PROFILE_CHANGED);
        }
        return REDIRECT;
    }

    @PostMapping("/preferred-points/{pointId}/remove")
    String removePoint(@PathVariable UUID pointId, RedirectAttributes redirect) {
        try {
            volunteers.removePreferredPoint(volunteers.getOwnProfile().id(), pointId);
            redirect.addFlashAttribute(SUCCESS, "Пункт вилучено.");
        } catch (BusinessException ex) {
            redirect.addFlashAttribute(ERROR, ex.getMessage());
        } catch (ObjectOptimisticLockingFailureException ex) {
            redirect.addFlashAttribute(ERROR, PROFILE_CHANGED);
        }
        return REDIRECT;
    }

    private void addPageData(Model model, VolunteerResponse profile) {
        Set<UUID> preferred = profile.preferredPoints().stream()
                .map(PreferredPointResponse::id).collect(Collectors.toSet());
        model.addAttribute("profile", profile);
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("suspended", profile.suspendedUntil() != null
                && clock.instant().isBefore(profile.suspendedUntil()));
        model.addAttribute("availablePoints", deliveries.getDestinationPoints().stream()
                .filter(point -> !preferred.contains(point.id())).toList());
    }
}

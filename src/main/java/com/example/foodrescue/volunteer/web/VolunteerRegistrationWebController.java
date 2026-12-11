package com.example.foodrescue.volunteer.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.volunteer.TransportType;
import com.example.foodrescue.volunteer.internal.VolunteerRegistrationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;

@Controller
@RequestMapping("/register")
public class VolunteerRegistrationWebController {
    private static final String VOLUNTEER_ROLE = "volunteer";

    private final VolunteerRegistrationService registration;
    private final String adminPhone;

    public VolunteerRegistrationWebController(VolunteerRegistrationService registration,
                                              @Value("${foodrescue.registration.admin-phone:}") String adminPhone) {
        this.registration = registration;
        this.adminPhone = adminPhone.trim();
    }

    @ModelAttribute
    public void options(Model model) {
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("adminPhone", adminPhone);
    }

    @GetMapping
    public String show(@RequestParam(name = "role", defaultValue = VOLUNTEER_ROLE) String role, Model model) {
        String registrationRole = switch (role) {
            case "donor", "coordinator" -> role;
            default -> VOLUNTEER_ROLE;
        };
        model.addAttribute("registrationRole", registrationRole);
        if (VOLUNTEER_ROLE.equals(registrationRole)) {
            model.addAttribute("form", new VolunteerRegistrationForm("", "", "", "", "", "", null, ""));
        }
        return "register";
    }

    @PostMapping
    public String register(@Valid @ModelAttribute("form") VolunteerRegistrationForm form,
                           BindingResult errors, Model model) {
        model.addAttribute("registrationRole", VOLUNTEER_ROLE);
        if (!Objects.equals(form.password(), form.passwordConfirmation())) {
            errors.rejectValue("passwordConfirmation", "mismatch", "Паролі не збігаються.");
        }
        if (!errors.hasErrors()) {
            try {
                registration.register(form.username(), form.password(), form.toRequest());
                return "redirect:/login?registered";
            } catch (BusinessException ex) {
                errors.reject("registration", ex.getMessage());
            } catch (DataIntegrityViolationException _) {
                errors.reject("registration", "Не вдалося зареєструватися. Перевірте, чи логін або email вже використовуються.");
            }
        }
        return "register";
    }
}

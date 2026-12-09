package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.organization.OrganizationRequest;
import com.example.foodrescue.organization.OrganizationResponse;
import com.example.foodrescue.organization.OrganizationService;
import com.example.foodrescue.organization.OrganizationType;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

import java.util.UUID;

@Controller
@RequestMapping("/organizations")
public class OrganizationWebController {

    private static final String LIST_VIEW = "lot/organizations";
    private static final String DETAILS_VIEW = "lot/organization-details";

    private final OrganizationService organizationService;

    public OrganizationWebController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DONOR', 'COORDINATOR')")
    public String list(Authentication authentication, Model model) {
        if (!isAdmin(authentication)) {
            return "redirect:/organizations/" + organizationService.getOwn().id();
        }
        fillList(model);
        model.addAttribute("form", new OrganizationRequest(null, OrganizationType.DONOR, null, null, null, null,
                null, null, null));
        return LIST_VIEW;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public String create(@Valid @ModelAttribute("form") OrganizationRequest form, BindingResult bindingResult,
                         Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            fillList(model);
            return LIST_VIEW;
        }
        try {
            OrganizationResponse created = organizationService.create(form);
            redirectAttributes.addFlashAttribute("successMessage", "Організацію створено. Верифікуйте її перед публікацією лотів.");
            return "redirect:/organizations/" + created.id();
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            fillList(model);
            return LIST_VIEW;
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DONOR', 'COORDINATOR')")
    public String details(@PathVariable UUID id, Authentication authentication, Model model) {
        OrganizationResponse organization = organizationService.getById(id);
        model.addAttribute("organization", organization);
        model.addAttribute("admin", isAdmin(authentication));
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", toRequest(organization));
        }
        return DETAILS_VIEW;
    }

    @PostMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public String update(@PathVariable UUID id, @Valid @ModelAttribute("form") OrganizationRequest form,
                         BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return detailsAfterError(id, model);
        }
        try {
            organizationService.update(id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Дані організації збережено.");
            return "redirect:/organizations/" + id;
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            return detailsAfterError(id, model);
        }
    }

    @PostMapping("/{id}/verification")
    @PreAuthorize("hasRole('ADMIN')")
    public String verify(@PathVariable UUID id, @RequestParam boolean verified, RedirectAttributes redirectAttributes) {
        try {
            organizationService.setVerified(id, verified);
            redirectAttributes.addFlashAttribute("successMessage",
                    verified ? "Організацію верифіковано." : "Верифікацію знято.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/organizations/" + id;
    }

    private String detailsAfterError(UUID id, Model model) {
        model.addAttribute("organization", organizationService.getById(id));
        model.addAttribute("admin", true);
        return DETAILS_VIEW;
    }

    private void fillList(Model model) {
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("types", OrganizationType.values());
    }

    private OrganizationRequest toRequest(OrganizationResponse organization) {
        return new OrganizationRequest(organization.name(), organization.type(), organization.taxId(),
                organization.contactPhone(), organization.city(), organization.street(), organization.building(),
                organization.latitude(), organization.longitude());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }
}

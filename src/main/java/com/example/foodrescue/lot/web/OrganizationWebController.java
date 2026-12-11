package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.organization.OrganizationRequest;
import com.example.foodrescue.organization.OrganizationResponse;
import com.example.foodrescue.organization.OrganizationService;
import com.example.foodrescue.organization.OrganizationType;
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
@RequestMapping("/organizations")
public class OrganizationWebController {
    private static final String ORGANIZATION_REDIRECT = "redirect:/organizations/";


    private static final String LIST_VIEW = "lot/organizations";
    private static final String DETAILS_VIEW = "lot/organization-details";

    private final OrganizationService organizationService;
    private final CurrentUser currentUser;

    public OrganizationWebController(OrganizationService organizationService, CurrentUser currentUser) {
        this.organizationService = organizationService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DONOR', 'COORDINATOR')")
    public String list(Model model) {
        if (!currentUser.hasRole("ADMIN")) {
            return ORGANIZATION_REDIRECT + organizationService.getOwn().id();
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
            OrganizationResponse created = organizationService.create(withCoordinates(form, null, null));
            redirectAttributes.addFlashAttribute(SUCCESS, "Організацію створено. Верифікуйте її перед публікацією лотів.");
            return ORGANIZATION_REDIRECT + created.id();
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            fillList(model);
            return LIST_VIEW;
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DONOR', 'COORDINATOR')")
    public String details(@PathVariable UUID id, Model model) {
        OrganizationResponse organization = organizationService.getById(id);
        model.addAttribute("organization", organization);
        model.addAttribute("admin", currentUser.hasRole("ADMIN"));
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
            OrganizationResponse existing = organizationService.getById(id);
            boolean sameAddress = existing.city().equals(form.city())
                    && existing.street().equals(form.street()) && existing.building().equals(form.building());
            organizationService.update(id, withCoordinates(form,
                    sameAddress ? existing.latitude() : null, sameAddress ? existing.longitude() : null));
            redirectAttributes.addFlashAttribute(SUCCESS, "Дані організації збережено.");
            return ORGANIZATION_REDIRECT + id;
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
            redirectAttributes.addFlashAttribute(SUCCESS,
                    verified ? "Організацію верифіковано." : "Верифікацію знято.");
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return ORGANIZATION_REDIRECT + id;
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

    private OrganizationRequest withCoordinates(OrganizationRequest form, Double latitude, Double longitude) {
        return new OrganizationRequest(form.name(), form.type(), form.taxId(), form.contactPhone(),
                form.city(), form.street(), form.building(), latitude, longitude);
    }

    private OrganizationRequest toRequest(OrganizationResponse organization) {
        return new OrganizationRequest(organization.name(), organization.type(), organization.taxId(),
                organization.contactPhone(), organization.city(), organization.street(), organization.building(),
                organization.latitude(), organization.longitude());
    }
}

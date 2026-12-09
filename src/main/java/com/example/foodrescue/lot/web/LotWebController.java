package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.BusinessException;
import com.example.foodrescue.common.CurrentUser;
import com.example.foodrescue.common.FoodCategory;
import com.example.foodrescue.common.FoodItemResponse;
import com.example.foodrescue.common.ItemUnit;
import com.example.foodrescue.common.LotResponse;
import com.example.foodrescue.common.LotStatus;
import com.example.foodrescue.common.StatusHistoryRecorder;
import com.example.foodrescue.common.StorageCondition;
import com.example.foodrescue.lot.FoodItemRequest;
import com.example.foodrescue.lot.LotRequest;
import com.example.foodrescue.lot.LotService;
import com.example.foodrescue.lot.QualityComplaintRequest;
import com.example.foodrescue.lot.QualityComplaintService;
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

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Controller
@RequestMapping("/lots")
public class LotWebController {

    private static final String FORM_VIEW = "lot/create-form";
    private static final String EDIT_VIEW = "lot/edit-form";
    private static final String SUCCESS = "successMessage";
    private static final String ERROR = "errorMessage";
    private static final Set<LotStatus> RECEIVED = Set.of(LotStatus.DELIVERED, LotStatus.CONFIRMED, LotStatus.DISPUTED);
    private static final Set<LotStatus> CANCELLABLE = Set.of(LotStatus.DRAFT, LotStatus.PENDING_MODERATION,
            LotStatus.PUBLISHED);

    private final LotService lotService;
    private final QualityComplaintService complaintService;
    private final StatusHistoryRecorder historyRecorder;
    private final CurrentUser currentUser;

    public LotWebController(LotService lotService,
                            QualityComplaintService complaintService,
                            StatusHistoryRecorder historyRecorder,
                            CurrentUser currentUser) {
        this.lotService = lotService;
        this.complaintService = complaintService;
        this.historyRecorder = historyRecorder;
        this.currentUser = currentUser;
    }

    @GetMapping
    public String list(@RequestParam(required = false) LotStatus status,
                       @RequestParam(required = false) FoodCategory category,
                       Model model) {
        model.addAttribute("lots", lotService.findAll(status, category, null));
        model.addAttribute("statuses", LotStatus.values());
        model.addAttribute("categories", FoodCategory.values());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedCategory", category);
        return "lot/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasRole('DONOR')")
    public String showCreateForm(Model model) {
        model.addAttribute("form", new LotForm());
        addOptions(model);
        return FORM_VIEW;
    }

    @PostMapping
    @PreAuthorize("hasRole('DONOR')")
    public String create(@Valid @ModelAttribute("form") LotForm form, BindingResult bindingResult,
                         Model model, RedirectAttributes redirectAttributes) {
        List<FoodItemRequest> items = collectItems(form, bindingResult);
        if (bindingResult.hasErrors()) {
            return backToForm(form, model, FORM_VIEW);
        }
        try {
            LotResponse created = lotService.create(toRequest(form, items));
            redirectAttributes.addFlashAttribute(SUCCESS, "Лот створено як чернетку.");
            return "redirect:/lots/" + created.id();
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            return backToForm(form, model, FORM_VIEW);
        }
    }

    @GetMapping("/{id}")
    public String details(@PathVariable UUID id, Authentication authentication, Model model) {
        LotResponse lot = lotService.getById(id);
        UUID profileId = currentUser.profileId();
        boolean owner = isDonor(authentication) && profileId != null && profileId.equals(lot.donorOrgId());
        model.addAttribute("lot", lot);
        model.addAttribute("history", historyRows(id));
        model.addAttribute("canEdit", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canPublish", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canDelete", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canCancel", owner && CANCELLABLE.contains(lot.status()));
        model.addAttribute("canOpenDelivery", owner && lot.status() == LotStatus.RESERVED);
        model.addAttribute("canComplain", hasRole(authentication, "COORDINATOR") && RECEIVED.contains(lot.status()));
        return "lot/details";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasRole('DONOR')")
    public String showEditForm(@PathVariable UUID id, Model model) {
        LotResponse lot = lotService.getById(id);
        model.addAttribute("form", toForm(lot));
        model.addAttribute("lotId", id);
        addOptions(model);
        return EDIT_VIEW;
    }

    @PostMapping("/{id}/edit")
    @PreAuthorize("hasRole('DONOR')")
    public String update(@PathVariable UUID id, @Valid @ModelAttribute("form") LotForm form,
                         BindingResult bindingResult, Model model, RedirectAttributes redirectAttributes) {
        List<FoodItemRequest> items = collectItems(form, bindingResult);
        model.addAttribute("lotId", id);
        if (bindingResult.hasErrors()) {
            return backToForm(form, model, EDIT_VIEW);
        }
        try {
            lotService.update(id, toRequest(form, items));
            redirectAttributes.addFlashAttribute(SUCCESS, "Зміни збережено.");
            return "redirect:/lots/" + id;
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            return backToForm(form, model, EDIT_VIEW);
        }
    }

    @PostMapping("/{id}/publication")
    @PreAuthorize("hasRole('DONOR')")
    public String publish(@PathVariable UUID id, RedirectAttributes redirectAttributes) {
        return act(id, redirectAttributes, () -> {
            LotResponse lot = lotService.publish(id);
            return lot.status() == LotStatus.PENDING_MODERATION
                    ? "Лот передано на премодерацію."
                    : "Лот опубліковано.";
        });
    }

    @PostMapping("/{id}/cancellation")
    @PreAuthorize("hasRole('DONOR')")
    public String cancel(@PathVariable UUID id, RedirectAttributes redirectAttributes) {
        return act(id, redirectAttributes, () -> {
            lotService.cancel(id);
            return "Лот скасовано.";
        });
    }

    @PostMapping("/{id}/deletion")
    @PreAuthorize("hasRole('DONOR')")
    public String delete(@PathVariable UUID id, RedirectAttributes redirectAttributes) {
        try {
            lotService.delete(id);
            redirectAttributes.addFlashAttribute(SUCCESS, "Чернетку видалено.");
            return "redirect:/lots";
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
            return "redirect:/lots/" + id;
        }
    }

    @PostMapping("/{id}/complaints")
    @PreAuthorize("hasRole('COORDINATOR')")
    public String complain(@PathVariable UUID id, @RequestParam String description,
                           RedirectAttributes redirectAttributes) {
        if (description == null || description.trim().length() < 5 || description.length() > 1000) {
            redirectAttributes.addFlashAttribute(ERROR, "Опис скарги має містити від 5 до 1000 символів.");
            return "redirect:/lots/" + id;
        }
        return act(id, redirectAttributes, () -> {
            complaintService.submit(new QualityComplaintRequest(id, description.trim()));
            return "Скаргу подано.";
        });
    }

    private String act(UUID id, RedirectAttributes redirectAttributes, java.util.function.Supplier<String> action) {
        try {
            redirectAttributes.addFlashAttribute(SUCCESS, action.get());
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            redirectAttributes.addFlashAttribute(ERROR, ex.getMessage());
        }
        return "redirect:/lots/" + id;
    }

    private List<FoodItemRequest> collectItems(LotForm form, BindingResult bindingResult) {
        List<FoodItemRequest> items = new ArrayList<>();
        for (int i = 0; i < form.getItems().size(); i++) {
            LotItemForm row = form.getItems().get(i);
            if (row.isBlank()) {
                continue;
            }
            boolean valid = validateRow(row, i, bindingResult);
            if (valid) {
                items.add(new FoodItemRequest(row.getName().trim(), row.getQuantity(), row.getUnit(),
                        row.getBestBefore()));
            }
        }
        if (items.isEmpty() && !bindingResult.hasFieldErrors("items[0].name")) {
            bindingResult.rejectValue("items[0].name", "items.required", "Додайте щонайменше одну позицію");
        }
        return items;
    }

    private boolean validateRow(LotItemForm row, int index, BindingResult bindingResult) {
        boolean valid = true;
        String prefix = "items[" + index + "].";
        if (row.getName() == null || row.getName().isBlank()) {
            bindingResult.rejectValue(prefix + "name", "item.name", "Назва продукту є обов’язковою");
            valid = false;
        }
        if (row.getQuantity() == null || row.getQuantity().doubleValue() < 0.1) {
            bindingResult.rejectValue(prefix + "quantity", "item.quantity", "Кількість має бути не менше 0.1");
            valid = false;
        }
        if (row.getUnit() == null) {
            bindingResult.rejectValue(prefix + "unit", "item.unit", "Оберіть одиницю виміру");
            valid = false;
        }
        return valid;
    }

    private LotRequest toRequest(LotForm form, List<FoodItemRequest> items) {
        return new LotRequest(
                currentUser.profileId(),
                form.getTitle(),
                form.getCategory(),
                items,
                form.getTotalWeightKg(),
                form.getStorageCondition(),
                form.getPickupAddress(),
                form.getPickupFrom().toInstant(ZoneOffset.UTC),
                form.getPickupTo().toInstant(ZoneOffset.UTC),
                form.getPickupLatitude(),
                form.getPickupLongitude());
    }

    private LotForm toForm(LotResponse lot) {
        LotForm form = new LotForm();
        form.setTitle(lot.title());
        form.setCategory(lot.category());
        form.setTotalWeightKg(lot.totalWeightKg());
        form.setStorageCondition(lot.storageCondition());
        form.setPickupAddress(lot.pickupAddress());
        form.setPickupLatitude(lot.pickupLatitude());
        form.setPickupLongitude(lot.pickupLongitude());
        form.setPickupFrom(lot.pickupFrom().atOffset(ZoneOffset.UTC).toLocalDateTime());
        form.setPickupTo(lot.pickupTo().atOffset(ZoneOffset.UTC).toLocalDateTime());
        List<LotItemForm> rows = new ArrayList<>();
        for (FoodItemResponse item : lot.items()) {
            LotItemForm row = new LotItemForm();
            row.setName(item.name());
            row.setQuantity(item.quantity());
            row.setUnit(item.unit());
            row.setBestBefore(item.bestBefore());
            rows.add(row);
        }
        form.setItems(rows);
        form.padItemRows();
        return form;
    }

    private List<HistoryRow> historyRows(UUID lotId) {
        UUID me = currentUser.userId();
        return historyRecorder.findByLot(lotId).stream()
                .map(entry -> new HistoryRow(entry.getFromStatus(), entry.getToStatus(), entry.getChangedAt(),
                        author(entry.getChangedByUserId(), me), entry.getComment()))
                .toList();
    }

    private String author(UUID author, UUID me) {
        if (author == null) {
            return "Система";
        }
        if (author.equals(me)) {
            return "Ви";
        }
        return author.toString().substring(0, 8);
    }

    private String backToForm(LotForm form, Model model, String view) {
        form.padItemRows();
        addOptions(model);
        return view;
    }

    private void addOptions(Model model) {
        model.addAttribute("categories", FoodCategory.values());
        model.addAttribute("units", ItemUnit.values());
        model.addAttribute("storages", StorageCondition.values());
    }

    private boolean isDonor(Authentication authentication) {
        return hasRole(authentication, "DONOR");
    }

    private boolean hasRole(Authentication authentication, String role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ("ROLE_" + role).equals(authority.getAuthority()));
    }
}

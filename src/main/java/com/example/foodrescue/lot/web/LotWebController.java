package com.example.foodrescue.lot.web;

import com.example.foodrescue.common.*;
import com.example.foodrescue.lot.*;
import com.example.foodrescue.security.UserDirectory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.example.foodrescue.common.FlashAttributes.ERROR;
import static com.example.foodrescue.common.FlashAttributes.SUCCESS;

@Controller
@RequestMapping("/lots")
public class LotWebController {
    private static final String LOT_REDIRECT = "redirect:/lots/";
    private static final String FORM_VIEW = "lot/create-form";
    private static final String EDIT_VIEW = "lot/edit-form";
    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final Set<LotStatus> RECEIVED = Set.of(LotStatus.DELIVERED, LotStatus.CONFIRMED, LotStatus.DISPUTED);

    private final LotService lotService;
    private final QualityComplaintService complaintService;
    private final StatusHistoryRecorder historyRecorder;
    private final CurrentUser currentUser;
    private final Validator validator;
    private final UserDirectory users;

    public LotWebController(LotService lotService,
                            QualityComplaintService complaintService,
                            StatusHistoryRecorder historyRecorder,
                            CurrentUser currentUser, Validator validator, UserDirectory users) {
        this.lotService = lotService;
        this.complaintService = complaintService;
        this.historyRecorder = historyRecorder;
        this.currentUser = currentUser;
        this.validator = validator;
        this.users = users;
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
            return LOT_REDIRECT + created.id();
        } catch (BusinessException ex) {
            WebErrors.rethrowAccessProblem(ex);
            bindingResult.reject("business", ex.getMessage());
            return backToForm(form, model, FORM_VIEW);
        }
    }

    @GetMapping("/{id}")
    public String details(@PathVariable UUID id, Model model) {
        LotResponse lot = lotService.getById(id);
        UUID profileId = currentUser.profileId();
        boolean owner = currentUser.hasRole("DONOR") && profileId != null && profileId.equals(lot.donorOrgId());
        model.addAttribute("lot", lot);
        model.addAttribute("history", historyRows(id));
        model.addAttribute("canEdit", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canPublish", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canDelete", owner && lot.status() == LotStatus.DRAFT);
        model.addAttribute("canCancel", owner && lot.status().canTransitionTo(LotStatus.CANCELLED));
        model.addAttribute("canOpenDelivery", owner && (lot.status() == LotStatus.RESERVED
                || lot.status() == LotStatus.PUBLISHED && lot.destinationPointId() != null
                || RECEIVED.contains(lot.status()) || lot.status() == LotStatus.PICKED_UP || lot.status() == LotStatus.FAILED));
        model.addAttribute("canComplain", currentUser.hasRole("COORDINATOR") && RECEIVED.contains(lot.status()));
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
            return LOT_REDIRECT + id;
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
    public String cancel(@PathVariable UUID id, @RequestParam(required = false) String reason,
                         RedirectAttributes redirectAttributes) {
        return act(id, redirectAttributes, () -> {
            lotService.cancel(id, reason);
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
            return LOT_REDIRECT + id;
        }
    }

    @PostMapping("/{id}/complaints")
    @PreAuthorize("hasRole('COORDINATOR')")
    public String complain(@PathVariable UUID id, @RequestParam(required = false) String description,
                           RedirectAttributes redirectAttributes) {
        QualityComplaintRequest request = new QualityComplaintRequest(id, description);
        Set<ConstraintViolation<QualityComplaintRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            redirectAttributes.addFlashAttribute(ERROR, violations.iterator().next().getMessage());
            return LOT_REDIRECT + id;
        }
        return act(id, redirectAttributes, () -> {
            complaintService.submit(request);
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
        return LOT_REDIRECT + id;
    }

    private List<FoodItemRequest> collectItems(LotForm form, BindingResult bindingResult) {
        List<FoodItemRequest> items = new ArrayList<>();
        for (int i = 0; i < form.getItems().size(); i++) {
            LotItemForm row = form.getItems().get(i);
            String prefix = "items[" + i + "].";
            if (row == null || row.isBlank()) {
                continue;
            }
            FoodItemRequest item = new FoodItemRequest(row.getName(), row.getQuantity(), row.getUnit(),
                    row.getBestBefore());
            for (ConstraintViolation<FoodItemRequest> violation : validator.validate(item)) {
                String field = prefix + violation.getPropertyPath();
                if (!bindingResult.hasFieldErrors(field)) {
                    bindingResult.rejectValue(field, "item.invalid", violation.getMessage());
                }
            }
            items.add(item);
        }
        if (items.isEmpty() && !bindingResult.hasFieldErrors("items*")) {
            form.padItemRows();
            bindingResult.rejectValue("items[0].name", "items.required", "Додайте щонайменше одну позицію");
        }
        return items;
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
                form.getPickupFrom().atZone(KYIV).toInstant(),
                form.getPickupTo().atZone(KYIV).toInstant(),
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
        form.setPickupFrom(lot.pickupFrom().atZone(KYIV).toLocalDateTime());
        form.setPickupTo(lot.pickupTo().atZone(KYIV).toLocalDateTime());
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
        var entries = historyRecorder.findByLot(lotId);
        var authors = users.authorLabels(entries.stream().map(LotStatusHistoryEntry::changedByUserId).toList(),
                currentUser.userId());
        return entries.stream()
                .map(entry -> new HistoryRow(entry.fromStatus(), entry.toStatus(), entry.changedAt(),
                        entry.changedByUserId() == null ? "Система" : authors.getOrDefault(entry.changedByUserId(), "Невідомий користувач"),
                        entry.comment()))
                .toList();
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
}

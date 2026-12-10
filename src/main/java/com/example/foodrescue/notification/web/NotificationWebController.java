package com.example.foodrescue.notification.web;

import com.example.foodrescue.notification.internal.NotificationResponse;
import com.example.foodrescue.notification.internal.NotificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

@Controller
@RequestMapping("/notifications")
class NotificationWebController {
    private final NotificationService service;
    private final NotificationLinks links;

    NotificationWebController(NotificationService service, NotificationLinks links) {
        this.service = service;
        this.links = links;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "false") boolean unread, Model model) {
        List<NotificationResponse> notifications = service.listOwn(unread);
        model.addAttribute("notifications", notifications);
        model.addAttribute("links", links.forNotifications(notifications));
        model.addAttribute("unread", unread);
        return "volunteer/notifications";
    }

    @PostMapping("/{id}/read")
    String markRead(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean unread,
                    RedirectAttributes redirect) {
        service.markOwnRead(id);
        if (unread) {
            redirect.addAttribute("unread", true);
        }
        return "redirect:/notifications";
    }
}

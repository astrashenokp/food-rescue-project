package com.example.foodrescue.notification.web;

import com.example.foodrescue.notification.internal.NotificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequestMapping("/notifications")
class NotificationWebController {
    private final NotificationService service;

    NotificationWebController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    String list(@RequestParam(defaultValue = "false") boolean unread, Model model) {
        model.addAttribute("notifications", service.listOwn(unread));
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

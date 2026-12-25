package com.example.demo.Controller;

import com.example.demo.service.OrderFeedbackService;
import com.example.demo.exception.BusinessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/feedback")
public class AdminFeedbackController {

    private static final int PAGE_SIZE = 15;
    private final OrderFeedbackService feedbackService;

    public AdminFeedbackController(OrderFeedbackService feedbackService) {
        this.feedbackService = feedbackService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer stars,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("feedback", feedbackService.search(keyword, stars, page, PAGE_SIZE));
        model.addAttribute("keyword", keyword);
        model.addAttribute("stars", stars);
        model.addAttribute("averageRating", feedbackService.averageRating());
        model.addAttribute("unreadCount", feedbackService.unreadCount());
        return "admin/feedback/list";
    }

    @PostMapping("/{id}/read")
    public String markRead(@PathVariable Long id, RedirectAttributes ra) {
        try {
            feedbackService.markRead(id);
            ra.addFlashAttribute("successMessage", "Feedback marked as read.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/feedback";
    }
}

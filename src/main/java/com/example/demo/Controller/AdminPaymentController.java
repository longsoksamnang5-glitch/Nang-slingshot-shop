package com.example.demo.Controller;

import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.OrderService;
import com.example.demo.service.PaymentService;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/admin/payments")
public class AdminPaymentController {

    private final PaymentService paymentService;
    private final OrderService orderService;

    public AdminPaymentController(PaymentService paymentService, OrderService orderService) {
        this.paymentService = paymentService;
        this.orderService = orderService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) PaymentStatus status,
                       @RequestParam(required = false) PaymentMethod method,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        var payments = paymentService.search(keyword, status, method, page, 15);
        model.addAttribute("payments", payments);
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        model.addAttribute("method", method);
        model.addAttribute("statuses", PaymentStatus.values());
        model.addAttribute("methods", PaymentMethod.values());
        model.addAttribute("totals", payments.totals());
        return "admin/payments/list";
    }

    @PostMapping("/{orderId}/mark-paid")
    public String markPaid(@PathVariable Long orderId,
                           @RequestParam(required = false) String keyword,
                           @RequestParam(required = false) PaymentStatus status,
                           @RequestParam(required = false) PaymentMethod method,
                           @RequestParam(defaultValue = "0") int page,
                           RedirectAttributes ra, Principal principal) {
        try {
            orderService.markPaid(orderId, principal.getName());
            ra.addFlashAttribute("successMessage", "Payment recorded");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        } catch (ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", "The payment changed at the same time. Please try again.");
        }
        return "redirect:/admin/payments?keyword=" + encode(keyword)
                + "&status=" + encode(status == null ? null : status.name())
                + "&method=" + encode(method == null ? null : method.name())
                + "&page=" + Math.max(page, 0);
    }

    private static String encode(String value) {
        return value == null ? "" : java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }
}

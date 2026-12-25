package com.example.demo.Controller;

import com.example.demo.exception.BusinessException;
import com.example.demo.dto.FeedbackForm;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.InvoiceService;
import com.example.demo.service.OrderFeedbackService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.validation.BindingResult;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/my-orders")
public class MyOrdersController {

    private static final int PAGE_SIZE = 10;
    private static final List<String> STEPS = List.of("Pending", "Confirmed", "Processing", "Shipped", "Delivered");

    private final CustomerOrderService customerOrderService;
    private final InvoiceService invoiceService;
    private final OrderFeedbackService orderFeedbackService;

    public MyOrdersController(CustomerOrderService customerOrderService, InvoiceService invoiceService) {
        this.customerOrderService = customerOrderService;
        this.invoiceService = invoiceService;
        this.orderFeedbackService = null;
    }

    @Autowired
    public MyOrdersController(CustomerOrderService customerOrderService, InvoiceService invoiceService,
                              OrderFeedbackService orderFeedbackService) {
        this.customerOrderService = customerOrderService;
        this.invoiceService = invoiceService;
        this.orderFeedbackService = orderFeedbackService;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Principal principal,
                       Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("orders", customerOrderService.myOrders(principal.getName(), page, PAGE_SIZE));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/";
        }
        return "shop/my-orders";
    }

    @GetMapping("/{orderNumber}")
    public String detail(@PathVariable String orderNumber, Principal principal,
                         Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("order", customerOrderService.myOrder(principal.getName(), orderNumber));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/my-orders";
        }
        model.addAttribute("feedbackForm", new FeedbackForm());
        model.addAttribute("steps", STEPS);
        return "shop/my-order-detail";
    }

    @GetMapping("/{orderNumber}/invoice")
    public String invoice(@PathVariable String orderNumber, Principal principal,
                          Model model, RedirectAttributes ra) {
        try {
            var invoice = invoiceService.forCustomer(principal.getName(), orderNumber);
            model.addAttribute("invoice", invoice);
            model.addAttribute("backUrl", "/my-orders/" + invoice.orderNumber());
            return "print/invoice";
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/my-orders";
        }
    }

    @PostMapping("/{orderNumber}/cancel")
    public String cancel(@PathVariable String orderNumber, Principal principal, RedirectAttributes ra) {
        try {
            customerOrderService.cancel(principal.getName(), orderNumber);
            ra.addFlashAttribute("successMessage", "Order " + orderNumber + " was cancelled.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        } catch (ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", "The order was changed at the same time. Please check it and try again.");
        }
        return "redirect:/my-orders/" + orderNumber;
    }

    @PostMapping("/{orderNumber}/received")
    public String received(@PathVariable String orderNumber, Principal principal, RedirectAttributes ra) {
        try {
            customerOrderService.markReceived(principal.getName(), orderNumber);
            ra.addFlashAttribute("successMessage", "The order is now marked as received.");
        } catch (BusinessException | ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", e instanceof ConcurrencyFailureException
                    ? "The order changed at the same time. Please try again."
                    : e.getMessage());
        }
        return "redirect:/my-orders/" + orderNumber;
    }

    @PostMapping("/{orderNumber}/feedback")
    public String feedback(@PathVariable String orderNumber,
                           @Valid @ModelAttribute("feedbackForm") FeedbackForm form,
                           BindingResult result,
                           Principal principal,
                           RedirectAttributes ra) {
        if (result.hasErrors()) {
            ra.addFlashAttribute("errorMessage", "Choose 1 to 5 stars and keep the comment to 500 characters.");
            return "redirect:/my-orders/" + orderNumber;
        }
        try {
            orderFeedbackService.submit(principal.getName(), orderNumber, form);
            ra.addFlashAttribute("successMessage", "Thank you! Your delivery feedback was submitted.");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/my-orders/" + orderNumber;
    }
}
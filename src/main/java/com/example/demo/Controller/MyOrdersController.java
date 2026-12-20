package com.example.demo.Controller;

import com.example.demo.exception.BusinessException;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.InvoiceService;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/my-orders")
public class MyOrdersController {

    private static final int PAGE_SIZE = 10;
    private static final List<String> STEPS = List.of("Pending", "Confirmed", "Processing", "Shipped", "Delivered");

    private final CustomerOrderService customerOrderService;
    private final InvoiceService invoiceService;

    public MyOrdersController(CustomerOrderService customerOrderService, InvoiceService invoiceService) {
        this.customerOrderService = customerOrderService;
        this.invoiceService = invoiceService;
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
}
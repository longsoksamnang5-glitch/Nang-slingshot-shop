package com.example.demo.Controller;

import com.example.demo.dto.OrderDetail;
import com.example.demo.dto.OrderForm;
import com.example.demo.dto.OrderStatusResult;
import com.example.demo.Entity.Order;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.InventoryService;
import com.example.demo.service.OrderService;
import com.example.demo.service.OrderFeedbackService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/admin/orders")
public class AdminOrderController {

    private static final int PAGE_SIZE = 15;
    private static final String BUSY_MESSAGE =
            "This order or its stock was changed by someone else at the same time. Please try again.";

    private final OrderService orderService;
    private final InventoryService inventoryService;
    private final OrderFeedbackService feedbackService;

    public AdminOrderController(OrderService orderService, InventoryService inventoryService,
                                OrderFeedbackService feedbackService) {
        this.orderService = orderService;
        this.inventoryService = inventoryService;
        this.feedbackService = feedbackService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    // ------------------------------------------------------------------ list

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) OrderStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("orders", orderService.search(keyword, status, page, PAGE_SIZE));
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        return "admin/orders/list";
    }

    // ------------------------------------------------------------------- new

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new OrderForm());
        return formView(model);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") OrderForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                Order order = orderService.createAdminOrder(form, principal.getName());
                ra.addFlashAttribute("successMessage", "Order " + order.getOrderNumber()
                        + " created (Pending). Stock is deducted when it reaches "
                        + orderService.getDeductAtLabel() + ".");
                return "redirect:/admin/orders/" + order.getId();
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (ConcurrencyFailureException e) {
                result.reject("business", BUSY_MESSAGE);
            }
        }
        return formView(model);
    }

    // ---------------------------------------------------------------- detail

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes ra) {
        OrderDetail order;
        try {
            order = orderService.getDetail(id);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/orders";
        }
        model.addAttribute("order", order);
        model.addAttribute("movements", inventoryService.getMovementsForOrder(id));
        model.addAttribute("orderFeedback", feedbackService.findForOrder(id).orElse(null));
        model.addAttribute("deductAtLabel", orderService.getDeductAtLabel());
        return "admin/orders/detail";
    }

    // --------------------------------------------------------------- actions

    @PostMapping("/{id}/status")
    public String changeStatus(@PathVariable Long id, @RequestParam OrderStatus status,
                               RedirectAttributes ra, Principal principal) {
        try {
            OrderStatusResult r = orderService.updateStatus(id, status, principal.getName());
            String message = "Order " + r.orderNumber() + " is now " + OrderService.label(r.to()) + ".";
            if (r.stockDeducted()) {
                message += " Stock was deducted.";
            }
            if (r.stockRestored()) {
                message += " Stock was returned to the shelf.";
            }
            ra.addFlashAttribute("successMessage", message);
            if (r.refundRequired()) {
                ra.addFlashAttribute("warningMessage",
                        "The payment was marked as refunded. Remember to return the money to the customer.");
            }
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        } catch (ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", BUSY_MESSAGE);
        }
        return "redirect:/admin/orders/" + id;
    }

    @PostMapping("/{id}/mark-paid")
    public String markPaid(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            orderService.markPaid(id, principal.getName());
            ra.addFlashAttribute("successMessage", "Payment recorded");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        } catch (ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", BUSY_MESSAGE);
        }
        return "redirect:/admin/orders/" + id;
    }

    // --------------------------------------------------------------- helpers

    private String formView(Model model) {
        model.addAttribute("products", orderService.productOptions());
        model.addAttribute("customers", orderService.customers());
        model.addAttribute("paymentMethods", PaymentMethod.values());
        return "admin/orders/form";
    }
}
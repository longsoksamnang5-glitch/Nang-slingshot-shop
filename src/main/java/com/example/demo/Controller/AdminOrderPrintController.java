package com.example.demo.Controller;

import com.example.demo.dto.InvoiceView;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.InvoiceService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/orders/{id}")
public class AdminOrderPrintController {

    private final InvoiceService invoiceService;

    public AdminOrderPrintController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping("/invoice")
    public String invoice(@PathVariable Long id, Model model, RedirectAttributes ra) {
        return show(id, "print/invoice", model, ra);
    }

    @GetMapping("/packing-slip")
    public String packingSlip(@PathVariable Long id, Model model, RedirectAttributes ra) {
        return show(id, "print/packing-slip", model, ra);
    }

    private String show(Long id, String view, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("invoice", invoiceService.forStaff(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/orders";
        }
        model.addAttribute("backUrl", "/admin/orders/" + id);
        return view;
    }
}
package com.example.demo.Controller;

import com.example.demo.dto.CartView;
import com.example.demo.dto.CheckoutForm;
import com.example.demo.dto.CustomerProfile;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CartService;
import com.example.demo.service.CustomerOrderService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

import java.security.Principal;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    private final CartService cartService;
    private final CustomerOrderService customerOrderService;

    public CheckoutController(CartService cartService, CustomerOrderService customerOrderService) {
        this.cartService = cartService;
        this.customerOrderService = customerOrderService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String page(HttpSession session, Principal principal, Model model, RedirectAttributes ra) {
        CartView cart = cartService.view(session, principal);
        String redirect = cartProblem(cart, ra);
        if (redirect != null) {
            return redirect;
        }
        CustomerProfile profile;
        try {
            profile = customerOrderService.profile(principal.getName());
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/cart";
        }
        CheckoutForm form = new CheckoutForm();
        form.setContactPhone(profile.phone());
        form.setShippingAddress(profile.address());
        model.addAttribute("form", form);
        return pageView(model, cart, profile);
    }

    @PostMapping
    public String placeOrder(@Valid @ModelAttribute("form") CheckoutForm form, BindingResult result,
                             HttpSession session, Principal principal, Model model, RedirectAttributes ra) {
        if ((form.getLatitude() == null) != (form.getLongitude() == null)) {
            result.reject("coordinates", "Latitude and longitude must be provided together");
        }
        if (form.getLatitude() != null && (
                form.getLatitude().compareTo(new BigDecimal("-90")) < 0
                        || form.getLatitude().compareTo(new BigDecimal("90")) > 0
                        || form.getLongitude().compareTo(new BigDecimal("-180")) < 0
                        || form.getLongitude().compareTo(new BigDecimal("180")) > 0)) {
            result.reject("coordinates", "The selected location is outside the valid range");
        }
        // One order at a time per visitor, so a double click cannot create two orders
        synchronized (WebUtils.getSessionMutex(session)) {
            CartView cart = cartService.view(session, principal);
            String redirect = cartProblem(cart, ra);
            if (redirect != null) {
                return redirect;
            }
            CustomerProfile profile;
            try {
                profile = customerOrderService.profile(principal.getName());
            } catch (BusinessException e) {
                ra.addFlashAttribute("errorMessage", e.getMessage());
                return "redirect:/cart";
            }

            if (!result.hasErrors()) {
                try {
                    String orderNumber = customerOrderService.placeOrder(principal.getName(), form,
                            cartService.toOrderLines(cart), cart.shippingFee());
                    cartService.clear(session, principal);
                    ra.addFlashAttribute("successMessage", "Thank you! Your order " + orderNumber + " has been placed.");
                    return "redirect:/my-orders/" + orderNumber;
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                } catch (ConcurrencyFailureException e) {
                    result.reject("business", "Something changed while placing your order. Please try again.");
                }
            }
            return pageView(model, cart, profile);
        }
    }

    // ---------------------------------------------------------------- helpers

    /** The cart must have items and no automatic corrections left to review. */
    private static String cartProblem(CartView cart, RedirectAttributes ra) {
        if (!cart.notices().isEmpty()) {
            ra.addFlashAttribute("warningMessage",
                    "Your cart was updated. " + String.join(" ", cart.notices()) + " Please review it.");
            return "redirect:/cart";
        }
        if (cart.isEmpty()) {
            ra.addFlashAttribute("errorMessage", "Your cart is empty.");
            return "redirect:/cart";
        }
        return null;
    }

    private String pageView(Model model, CartView cart, CustomerProfile profile) {
        Map<PaymentMethod, String> options = new LinkedHashMap<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            options.put(method, CustomerOrderService.methodLabel(method));
        }
        model.addAttribute("cart", cart);
        model.addAttribute("customerName", profile.fullName());
        model.addAttribute("paymentOptions", options);
        return "shop/checkout";
    }
}
package com.example.demo.Controller;

import com.example.demo.dto.CartChange;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CartService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.net.URI;
import java.security.Principal;

@Controller
@RequestMapping("/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public String view(HttpSession session, Principal principal, Model model) {
        model.addAttribute("cart", cartService.view(session, principal));
        return "shop/cart";
    }

    @PostMapping("/add")
    public String add(@RequestParam Long productId,
                      @RequestParam(defaultValue = "1") int quantity,
                      HttpSession session, HttpServletRequest request, Principal principal,
                      RedirectAttributes ra) {
        try {
            CartChange change = cartService.add(session, principal, productId, quantity);
            if (change.limited()) {
                ra.addFlashAttribute("warningMessage", "Only " + change.quantity() + " of \""
                        + change.productName() + "\" available. Your cart now has " + change.quantity() + ".");
            } else {
                ra.addFlashAttribute("successMessage", "\"" + change.productName() + "\" added to your cart.");
            }
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:" + backUrl(request);
    }

    @PostMapping("/update")
    public String update(@RequestParam Long productId, @RequestParam int quantity,
                         HttpSession session, Principal principal, RedirectAttributes ra) {
        try {
            if (quantity < 1) {
                cartService.remove(session, principal, productId);
            } else {
                CartChange change = cartService.setQuantity(session, principal, productId, quantity);
                if (change.limited()) {
                    ra.addFlashAttribute("warningMessage", "Only " + change.quantity() + " of \""
                            + change.productName() + "\" available.");
                }
            }
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/remove")
    public String remove(@RequestParam Long productId, HttpSession session, Principal principal) {
        cartService.remove(session, principal, productId);
        return "redirect:/cart";
    }

    /** Sends the visitor back to the page they came from. Only a path on this site is ever used. */
    private static String backUrl(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        if (referer != null) {
            try {
                URI uri = URI.create(referer);
                String path = uri.getRawPath();
                if (uri.getHost() != null && uri.getHost().equalsIgnoreCase(request.getServerName())
                        && path != null && path.startsWith("/") && !path.startsWith("//")) {
                    return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
                }
            } catch (IllegalArgumentException ignored) {
                // malformed Referer: use the default below
            }
        }
        return "/products";
    }
}
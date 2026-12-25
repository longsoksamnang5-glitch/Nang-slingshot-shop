package com.example.demo.Controller;

import com.example.demo.dto.ShopInfo;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.service.CartService;
import com.example.demo.service.SettingsService;
import com.example.demo.service.OrderFeedbackService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalModelAttributes {

    private final ProductRepository productRepository;
    private final CartService cartService;
    private final SettingsService settingsService;
    private final OrderFeedbackService orderFeedbackService;

    public GlobalModelAttributes(ProductRepository productRepository, CartService cartService,
                                 SettingsService settingsService,
                                 OrderFeedbackService orderFeedbackService) {
        this.productRepository = productRepository;
        this.cartService = cartService;
        this.settingsService = settingsService;
        this.orderFeedbackService = orderFeedbackService;
    }

    @ModelAttribute("shop")
    public ShopInfo shop() {
        return settingsService.get().toInfo();
    }

    @ModelAttribute("currentUsername")
    public String currentUsername() {
        Authentication auth = currentAuth();
        return auth == null ? null : auth.getName();
    }

    @ModelAttribute("isAdmin")
    public boolean isAdmin() {
        return hasRole("ROLE_ADMIN");
    }

    /** Admin or Staff: may open the dashboard. */
    @ModelAttribute("isStaff")
    public boolean isStaff() {
        return hasRole("ROLE_ADMIN") || hasRole("ROLE_STAFF");
    }

    @ModelAttribute("isCustomer")
    public boolean isCustomer() {
        return hasRole("ROLE_CUSTOMER");
    }

    /** Number of items in the visitor's cart (never creates a session). */
    @ModelAttribute("cartCount")
    public int cartCount(HttpServletRequest request) {
        Authentication auth = currentAuth();
        return cartService.count(request.getSession(false), auth);
    }

    /** Number of low-stock plus out-of-stock products. Only calculated on admin pages. */
    @ModelAttribute("stockAlertCount")
    public Long stockAlertCount(HttpServletRequest request) {
        boolean adminPage = request.getRequestURI().startsWith(request.getContextPath() + "/admin");
        if (!adminPage || currentAuth() == null) {
            return null;
        }
        return productRepository.countLowStock() + productRepository.countOutOfStock();
    }

    @ModelAttribute("feedbackUnreadCount")
    public Long feedbackUnreadCount(HttpServletRequest request) {
        boolean adminPage = request.getRequestURI().startsWith(request.getContextPath() + "/admin");
        if (!adminPage || !isAdmin()) {
            return null;
        }
        return orderFeedbackService.unreadCount();
    }

    private boolean hasRole(String role) {
        Authentication auth = currentAuth();
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(role));
    }

    private Authentication currentAuth() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return auth;
    }
}
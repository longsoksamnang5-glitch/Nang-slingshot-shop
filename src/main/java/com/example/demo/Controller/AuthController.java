package com.example.demo.Controller;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.config.OtpAwareRememberMeServices;
import com.example.demo.service.CartService;
import com.example.demo.service.EmailVerificationService;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
public class AuthController {

    private static final String PENDING_LOGIN = "PENDING_LOGIN_USERNAME";
    private static final String PENDING_REGISTRATION = "PENDING_REGISTRATION_USERNAME";
    private static final String PENDING_PURPOSE = "PENDING_EMAIL_AUTH_PURPOSE";
    private static final String PENDING_REMEMBER_ME = "PENDING_REMEMBER_ME";
    private static final String PENDING_AUCTION_RETURN = "PENDING_AUCTION_RETURN";

    private final EmailVerificationService verificationService;
    private final ApplicationUserRepository userRepository;
    private final CartService cartService;
    private final OtpAwareRememberMeServices rememberMeServices;
    @Value("${app.google.enabled:false}")
    private boolean googleLoginEnabled;

    public AuthController(EmailVerificationService verificationService,
                          ApplicationUserRepository userRepository,
                          CartService cartService,
                          OtpAwareRememberMeServices rememberMeServices) {
        this.verificationService = verificationService;
        this.userRepository = userRepository;
        this.cartService = cartService;
        this.rememberMeServices = rememberMeServices;
    }

    @GetMapping("/login")
    public String login(@RequestParam(name = "continue", required = false) String continuePath,
                        @RequestParam MultiValueMap<String, String> requestParams,
                        HttpSession session, Model model) {
        String returnPath = rememberAuctionReturn(session, continuePath);
        model.addAttribute("googleLoginEnabled", googleLoginEnabled);
        model.addAttribute("continuePath", returnPath);
        model.addAttribute("loginError", requestParams.containsKey("error"));
        model.addAttribute("loginLocked", requestParams.containsKey("locked"));
        model.addAttribute("loggedOut", requestParams.containsKey("logout"));
        model.addAttribute("registered", requestParams.containsKey("registered"));
        model.addAttribute("emailVerified", requestParams.containsKey("emailVerified"));
        model.addAttribute("emailRequired", requestParams.containsKey("emailRequired"));
        model.addAttribute("emailError", requestParams.containsKey("emailError"));
        model.addAttribute("googleError", requestParams.containsKey("googleError"));
        model.addAttribute("passwordReset", requestParams.containsKey("passwordReset"));
        model.addAttribute("passwordPanelOpen", requestParams.containsKey("error")
                || requestParams.containsKey("locked"));
        return "login";
    }

    @GetMapping("/verify-email")
    public String verifyPage(HttpSession session, Model model) {
        String username = pendingUsername(session);
        EmailAuthPurpose purpose = pendingPurpose(session);
        if (username == null || purpose == null) {
            return "redirect:/login";
        }
        ApplicationUser user = userRepository.findByUsernameIgnoreCase(username).orElse(null);
        if (user == null) {
            clearPending(session);
            return "redirect:/login";
        }
        EmailVerificationService.TokenStatus status = verificationService.getStatus(username, purpose);
        model.addAttribute("emailMasked", maskEmail(emailOf(user)));
        model.addAttribute("purpose", purpose.name());
        model.addAttribute("expiresAt", status.expiresAt() == null ? 0 : status.expiresAt().toEpochMilli());
        model.addAttribute("resendAvailableAt", status.resendAvailableAt().toEpochMilli());
        model.addAttribute("hasActiveCode", status.active());
        return "verify-email";
    }

    @PostMapping("/verify-email")
    public String verify(@RequestParam("code") String code,
                         HttpServletRequest request,
                         HttpServletResponse response,
                         HttpSession session,
                         Model model) {
        String username = pendingUsername(session);
        EmailAuthPurpose purpose = pendingPurpose(session);
        if (username == null || purpose == null) {
            return "redirect:/login";
        }
        ApplicationUser user = verificationService.verifyCode(username, code, purpose).orElse(null);
        if (user == null) {
            model.addAttribute("errorMessage", "The code is invalid, expired, or has reached the attempt limit.");
            populateVerificationModel(username, purpose, model);
            return "verify-email";
        }

        if (purpose == EmailAuthPurpose.REGISTRATION) {
            clearPending(session);
            return "redirect:/login?registered";
        }
        if (purpose == EmailAuthPurpose.EMAIL_CHANGE) {
            clearPending(session);
            return "redirect:/login?emailVerified";
        }

        if (!user.isEnabled() || !user.isEmailVerified()) {
            clearPending(session);
            return "redirect:/login?error";
        }

        List<SimpleGrantedAuthority> authorities =
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        user.getUsername(), null, authorities);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        boolean rememberMe = Boolean.TRUE.equals(session.getAttribute(PENDING_REMEMBER_ME));
        clearPending(session);
        rememberMeServices.loginSuccessAfterOtp(request, response, authentication, rememberMe);

        if (user.getRole().name().equals("CUSTOMER")) {
            cartService.mergeSessionCart(user.getUsername(), session);
            if (cartService.count(session, authentication) > 0) {
                session.removeAttribute(PENDING_AUCTION_RETURN);
                return "redirect:/cart";
            }
            String returnPath = pendingAuctionReturn(session);
            session.removeAttribute(PENDING_AUCTION_RETURN);
            if (returnPath != null) {
                return "redirect:" + returnPath;
            }
            return "redirect:/";
        }
        session.removeAttribute(PENDING_AUCTION_RETURN);
        return "redirect:/admin/dashboard";
    }

    @PostMapping("/verify-email/resend")
    public String resend(HttpSession session, Model model) {
        String username = pendingUsername(session);
        EmailAuthPurpose purpose = pendingPurpose(session);
        if (username == null || purpose == null) {
            return "redirect:/login";
        }
        try {
            verificationService.sendCodeForUsername(username, purpose);
        } catch (IllegalStateException e) {
            model.addAttribute("errorMessage", e.getMessage());
            populateVerificationModel(username, purpose, model);
            return "verify-email";
        }
        return "redirect:/verify-email";
    }

    public static void startVerification(HttpSession session, String username, EmailAuthPurpose purpose) {
        session.removeAttribute(PENDING_LOGIN);
        session.removeAttribute(PENDING_REMEMBER_ME);
        session.setAttribute(PENDING_REGISTRATION, username);
        session.setAttribute(PENDING_PURPOSE, purpose.name());
    }

    public static void startLoginVerification(HttpSession session, String username) {
        session.removeAttribute(PENDING_REGISTRATION);
        session.setAttribute(PENDING_LOGIN, username);
        session.setAttribute(PENDING_PURPOSE, EmailAuthPurpose.LOGIN.name());
        session.setAttribute(PENDING_REMEMBER_ME, false);
    }

    public static String rememberAuctionReturn(HttpSession session, String candidate) {
        if (candidate != null && candidate.matches("/auctions/[1-9][0-9]*")) {
            session.setAttribute(PENDING_AUCTION_RETURN, candidate);
        }
        return pendingAuctionReturn(session);
    }

    public static String consumeAuctionReturn(HttpSession session, String candidate) {
        rememberAuctionReturn(session, candidate);
        String target = pendingAuctionReturn(session);
        session.removeAttribute(PENDING_AUCTION_RETURN);
        return target;
    }

    private static String pendingAuctionReturn(HttpSession session) {
        Object target = session.getAttribute(PENDING_AUCTION_RETURN);
        return target instanceof String value && value.matches("/auctions/[1-9][0-9]*")
                ? value : null;
    }

    private void populateVerificationModel(String username, EmailAuthPurpose purpose, Model model) {
        ApplicationUser user = userRepository.findByUsernameIgnoreCase(username).orElse(null);
        EmailVerificationService.TokenStatus status = verificationService.getStatus(username, purpose);
        model.addAttribute("emailMasked", user == null ? "your email" : maskEmail(emailOf(user)));
        model.addAttribute("purpose", purpose.name());
        model.addAttribute("expiresAt", status.expiresAt() == null ? 0 : status.expiresAt().toEpochMilli());
        model.addAttribute("resendAvailableAt", status.resendAvailableAt().toEpochMilli());
        model.addAttribute("hasActiveCode", status.active());
    }

    private static String pendingUsername(HttpSession session) {
        Object pending = session.getAttribute(PENDING_LOGIN);
        return pending instanceof String ? (String) pending
                : (String) session.getAttribute(PENDING_REGISTRATION);
    }

    private static EmailAuthPurpose pendingPurpose(HttpSession session) {
        String purpose = (String) session.getAttribute(PENDING_PURPOSE);
        return purpose == null ? null : EmailAuthPurpose.valueOf(purpose);
    }

    private static void clearPending(HttpSession session) {
        session.removeAttribute(PENDING_LOGIN);
        session.removeAttribute(PENDING_REGISTRATION);
        session.removeAttribute(PENDING_PURPOSE);
        session.removeAttribute(PENDING_REMEMBER_ME);
    }

    private static String emailOf(ApplicationUser user) {
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            return user.getEmail();
        }
        return user.getCustomer() == null ? null : user.getCustomer().getEmail();
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "your email";
        }
        String[] parts = email.split("@", 2);
        String name = parts[0];
        String visible = name.length() <= 2 ? name : name.substring(0, 2);
        return visible + "***@" + parts[1];
    }

    public static final String PENDING_LOGIN_SESSION_KEY = PENDING_LOGIN;
    public static final String PENDING_REGISTRATION_SESSION_KEY = PENDING_REGISTRATION;
    public static final String PENDING_PURPOSE_SESSION_KEY = PENDING_PURPOSE;
    public static final String PENDING_REMEMBER_ME_SESSION_KEY = PENDING_REMEMBER_ME;
}
package com.example.demo.Controller;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.service.CartService;
import com.example.demo.service.VerificationCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class EmailCodeAuthController {

    private static final Logger logger = LoggerFactory.getLogger(EmailCodeAuthController.class);
    private static final String GENERIC_SEND_MESSAGE =
            "If this Gmail address is linked to an active account, a verification code will be sent.";
    private static final String GENERIC_VERIFY_ERROR =
            "The code is incorrect, expired, or has reached the maximum attempt limit.";

    private final VerificationCodeService verificationCodeService;
    private final CartService cartService;

    public EmailCodeAuthController(VerificationCodeService verificationCodeService,
                                   CartService cartService) {
        this.verificationCodeService = verificationCodeService;
        this.cartService = cartService;
    }

    @PostMapping("/auth/send-code")
    public ResponseEntity<AuthResponse> sendCode(
            @RequestParam String email,
            @RequestParam(name = "continue", required = false) String continuePath,
            HttpSession session) {
        try {
            verificationCodeService.sendCode(email);
            AuthController.rememberAuctionReturn(session, continuePath);
            return ResponseEntity.accepted()
                    .body(new AuthResponse(GENERIC_SEND_MESSAGE, null, 60));
        } catch (VerificationCodeService.InvalidGmailAddressException ex) {
            return ResponseEntity.badRequest()
                    .body(new AuthResponse(ex.getMessage(), null, 0));
        } catch (IllegalStateException | MailException ex) {
            logger.warn("Email verification delivery failed ({}): {}",
                    ex.getClass().getName(), ex.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new AuthResponse("Email verification is temporarily unavailable. Try again later.",
                            null, 0));
        }
    }

    @PostMapping("/auth/verify-code")
    public ResponseEntity<AuthResponse> verifyCode(
            @RequestParam String email,
            @RequestParam String code,
            @RequestParam(name = "continue", required = false) String continuePath,
            HttpServletRequest request) {
        VerificationCodeService.VerificationResult result;
        try {
            result = verificationCodeService.verifyCode(email, code);
        } catch (VerificationCodeService.InvalidGmailAddressException ex) {
            return ResponseEntity.badRequest()
                    .body(new AuthResponse(ex.getMessage(), null, 0));
        }
        if (!result.isVerified()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new AuthResponse(GENERIC_VERIFY_ERROR, null, 0));
        }

        ApplicationUser user = result.user();
        HttpSession session = request.getSession(true);
        request.changeSessionId();
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        user.getUsername(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

        String redirectUrl = authenticatedRedirect(user, session, authentication, continuePath);
        return ResponseEntity.ok(new AuthResponse("Signed in successfully.", redirectUrl, 0));
    }

    private String authenticatedRedirect(ApplicationUser user,
                                         HttpSession session,
                                         UsernamePasswordAuthenticationToken authentication,
                                         String continuePath) {
        if (user.getRole().name().equals("ADMIN") || user.getRole().name().equals("STAFF")) {
            AuthController.consumeAuctionReturn(session, continuePath);
            return "/admin/dashboard";
        }

        cartService.mergeSessionCart(user.getUsername(), session);
        if (cartService.count(session, authentication) > 0) {
            AuthController.consumeAuctionReturn(session, continuePath);
            return "/cart";
        }

        String returnPath = AuthController.consumeAuctionReturn(session, continuePath);
        return returnPath == null ? "/" : returnPath;
    }

    public record AuthResponse(String message, String redirectUrl, int retryAfterSeconds) {
    }
}

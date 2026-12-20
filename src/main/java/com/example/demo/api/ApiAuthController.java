package com.example.demo.api;

import com.example.demo.dto.ApiLoginRequest;
import com.example.demo.dto.ApiEmailCodeRequest;
import com.example.demo.dto.ApiEmailRequest;
import com.example.demo.dto.ApiRegisterRequest;
import com.example.demo.dto.ApiUserResponse;
import com.example.demo.dto.RegisterForm;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.config.OtpAwareRememberMeServices;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.service.AccountService;
import com.example.demo.service.EmailVerificationService;
import com.example.demo.service.LoginAttemptService;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/auth")
public class ApiAuthController {

    private final AccountService accountService;
    private final ApplicationUserRepository userRepository;
    private final EmailVerificationService verificationService;
    private final LoginAttemptService loginAttemptService;
    private final OtpAwareRememberMeServices rememberMeServices;

    public ApiAuthController(AccountService accountService,
                             ApplicationUserRepository userRepository,
                             EmailVerificationService verificationService,
                             LoginAttemptService loginAttemptService,
                             OtpAwareRememberMeServices rememberMeServices) {
        this.accountService = accountService;
        this.userRepository = userRepository;
        this.verificationService = verificationService;
        this.loginAttemptService = loginAttemptService;
        this.rememberMeServices = rememberMeServices;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiUserResponse> register(@Valid @RequestBody ApiRegisterRequest request) {
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new BusinessException("The passwords do not match");
        }
        RegisterForm form = new RegisterForm();
        form.setFullName(request.getFullName());
        form.setUsername(request.getUsername());
        form.setEmail(request.getEmail());
        form.setPhone(request.getPhone());
        form.setAddress(request.getAddress());
        form.setPassword(request.getPassword());
        form.setConfirmPassword(request.getConfirmPassword());
        accountService.register(form);
        verificationService.sendCodeForEmail(request.getEmail(), EmailAuthPurpose.REGISTRATION);

        ApplicationUser user = userRepository.findByUsernameIgnoreCase(request.getUsername().trim())
                .orElseThrow(() -> new BusinessException("Account not found"));
        return ResponseEntity.created(URI.create("/api/auth/register"))
                .body(toUser(user));
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody ApiEmailCodeRequest request) {
        verificationService.verifyCodeByEmail(request.getEmail(), request.getCode(),
                EmailAuthPurpose.REGISTRATION)
                .orElseThrow(() -> new BadCredentialsException("The code is invalid or expired"));
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendVerification(@Valid @RequestBody ApiEmailRequest request) {
        verificationService.sendCodeForEmail(request.getEmail(), EmailAuthPurpose.REGISTRATION);
    }

    @PostMapping("/login")
    public ApiUserResponse login(@Valid @RequestBody ApiLoginRequest request,
                                 HttpServletRequest httpRequest) {
        String attemptKey = LoginAttemptService.key(
                httpRequest.getRemoteAddr(), request.getUsername());
        if (loginAttemptService.isBlocked(attemptKey)) {
            throw new BadCredentialsException("Wrong username or password");
        }
        try {
            httpRequest.login(request.getUsername().trim(),
                    request.getPassword());
        } catch (Exception ex) {
            loginAttemptService.recordFailure(attemptKey);
            throw new BadCredentialsException("Wrong username or password");
        }
        ApplicationUser user = userRepository.findByUsernameIgnoreCase(request.getUsername().trim())
                .or(() -> userRepository.findByEmailIgnoreCase(request.getUsername().trim()))
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(request.getUsername().trim()))
                .orElseThrow(() -> new BadCredentialsException("Wrong username or password"));
        loginAttemptService.recordSuccess(attemptKey);
        return toUser(user);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        SecurityContextHolder.clearContext();
        rememberMeServices.clearCookie(request, response);
        jakarta.servlet.http.HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }

    private static ApiUserResponse toUser(ApplicationUser user) {
        return new ApiUserResponse(user.getId(), user.getUsername(),
                user.getFullName(), user.getRole());
    }
}

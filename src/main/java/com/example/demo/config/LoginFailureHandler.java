package com.example.demo.config;

import com.example.demo.service.LoginAttemptService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class LoginFailureHandler implements AuthenticationFailureHandler {

    private final LoginAttemptService attempts;

    public LoginFailureHandler(LoginAttemptService attempts) {
        this.attempts = attempts;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception)
            throws IOException, ServletException {
        String key = key(request);
        attempts.recordFailure(key);
        String parameter = attempts.isBlocked(key) ? "locked" : "error";
        response.sendRedirect(request.getContextPath() + "/login?" + parameter);
    }

    public static String key(HttpServletRequest request) {
        return LoginAttemptService.key(request.getRemoteAddr(), request.getParameter("username"));
    }
}

package com.example.demo.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;

import java.security.SecureRandom;
import java.util.Base64;

public class RememberMeCookieServices implements RememberMeServices {

    private final TokenBasedRememberMeServices delegate;

    public RememberMeCookieServices(String configuredKey, UserDetailsService userDetailsService) {
        String key = configuredKey == null || configuredKey.isBlank()
                ? generatedKey()
                : configuredKey;
        this.delegate = new TokenBasedRememberMeServices(key, userDetailsService);
        this.delegate.setParameter("remember-me");
        this.delegate.setTokenValiditySeconds(14 * 24 * 60 * 60);
    }

    @Override
    public Authentication autoLogin(HttpServletRequest request, HttpServletResponse response) {
        return delegate.autoLogin(request, response);
    }

    @Override
    public void loginFail(HttpServletRequest request, HttpServletResponse response) {
        delegate.loginFail(request, response);
    }

    @Override
    public void loginSuccess(HttpServletRequest request, HttpServletResponse response,
                             Authentication successfulAuthentication) {
        delegate.loginSuccess(request, response, successfulAuthentication);
    }

    public void clearCookie(HttpServletRequest request, HttpServletResponse response) {
        delegate.loginFail(request, response);
    }

    private static String generatedKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}

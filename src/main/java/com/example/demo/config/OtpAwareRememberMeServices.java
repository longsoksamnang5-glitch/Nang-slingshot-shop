package com.example.demo.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.RememberMeServices;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;

import java.security.SecureRandom;
import java.util.Base64;

public class OtpAwareRememberMeServices implements RememberMeServices {

    private static final String OTP_VERIFIED = OtpAwareRememberMeServices.class.getName() + ".OTP_VERIFIED";
    private final TokenBasedRememberMeServices delegate;

    public OtpAwareRememberMeServices(String configuredKey, UserDetailsService userDetailsService) {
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
        if (Boolean.TRUE.equals(request.getAttribute(OTP_VERIFIED))) {
            delegate.loginSuccess(request, response, successfulAuthentication);
        } else {
            delegate.loginFail(request, response);
        }
    }

    public void loginSuccessAfterOtp(HttpServletRequest request, HttpServletResponse response,
                                     Authentication authentication, boolean rememberMe) {
        if (!rememberMe) {
            return;
        }
        HttpServletRequestWrapper verifiedRequest = new HttpServletRequestWrapper(request) {
            @Override
            public String getParameter(String name) {
                return "remember-me".equals(name) ? "true" : super.getParameter(name);
            }
        };
        verifiedRequest.setAttribute(OTP_VERIFIED, true);
        delegate.loginSuccess(verifiedRequest, response, authentication);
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

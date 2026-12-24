package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;

@Service
public class GoogleOidcUserService
        implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;
    private final ApplicationUserRepository userRepository;

    @Autowired
    public GoogleOidcUserService(ApplicationUserRepository userRepository) {
        this(userRepository, new OidcUserService());
    }

    GoogleOidcUserService(ApplicationUserRepository userRepository,
                          OAuth2UserService<OidcUserRequest, OidcUser> delegate) {
        this.userRepository = userRepository;
        this.delegate = delegate;
    }

    @Override
    @Transactional
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser googleUser = delegate.loadUser(userRequest);
        String email = googleUser.getAttribute("email");
        Boolean emailVerified = googleUser.getAttribute("email_verified");
        if (email == null || email.isBlank() || !Boolean.TRUE.equals(emailVerified)) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("unverified_google_email"),
                    "Google did not provide a verified email address");
        }

        ApplicationUser applicationUser = userRepository.findByEmailIgnoreCase(email)
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(email))
                .orElse(null);

        Collection<GrantedAuthority> authorities = new ArrayList<>(googleUser.getAuthorities());
        if (applicationUser == null) {
            authorities.add(new SimpleGrantedAuthority("ROLE_GOOGLE_SIGNUP"));
        } else {
            if (!applicationUser.isEnabled()) {
                throw new OAuth2AuthenticationException(
                        new OAuth2Error("disabled_account"),
                        "This account is disabled");
            }
            if (!Boolean.TRUE.equals(applicationUser.getEmailVerified())) {
                throw new OAuth2AuthenticationException(
                        new OAuth2Error("account_email_unverified"),
                        "Sign in with the account password before linking Google");
            }
            boolean changed = false;
            if (applicationUser.getEmail() == null
                    || !applicationUser.getEmail().equalsIgnoreCase(email)) {
                applicationUser.setEmail(email);
                changed = true;
            }
            if (changed) {
                userRepository.save(applicationUser);
            }
            authorities.add(new SimpleGrantedAuthority("ROLE_" + applicationUser.getRole().name()));
        }

        return new DefaultOidcUser(authorities, googleUser.getIdToken(), googleUser.getUserInfo(), "email");
    }
}

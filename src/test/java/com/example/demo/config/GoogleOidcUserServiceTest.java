package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleOidcUserServiceTest {

    private final ApplicationUserRepository userRepository = mock(ApplicationUserRepository.class);
    private final OidcUserRequest request = mock(OidcUserRequest.class);

    @Test
    void rejectsGoogleIdentityWithoutVerifiedEmail() {
        GoogleOidcUserService service = serviceFor(googleUser("sam@example.com", false));

        assertThrows(OAuth2AuthenticationException.class, () -> service.loadUser(request));

        verifyNoInteractions(userRepository);
    }

    @Test
    void marksNewVerifiedGoogleEmailForCustomerSignup() {
        GoogleOidcUserService service = serviceFor(googleUser("sam@example.com", true));
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByCustomerEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());

        OidcUser result = service.loadUser(request);

        assertEquals("sam@example.com", result.getName());
        assertTrue(result.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_GOOGLE_SIGNUP")));
        verify(userRepository, never()).save(any());
    }

    @Test
    void returnsTheExistingApplicationRoleForMatchedEmail() {
        GoogleOidcUserService service = serviceFor(googleUser("sam@example.com", true));
        ApplicationUser user = new ApplicationUser();
        user.setUsername("sam");
        user.setEmail("sam@example.com");
        user.setRole(Role.CUSTOMER);
        user.setEmailVerified(true);
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));

        OidcUser result = service.loadUser(request);

        assertTrue(result.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_CUSTOMER")));
        assertFalse(result.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_GOOGLE_SIGNUP")));
        verify(userRepository, never()).save(any());
    }

    @Test
    void refusesToLinkAnUnverifiedPasswordAccount() {
        GoogleOidcUserService service = serviceFor(googleUser("sam@example.com", true));
        ApplicationUser user = new ApplicationUser();
        user.setUsername("sam");
        user.setEmail("sam@example.com");
        user.setRole(Role.CUSTOMER);
        user.setEmailVerified(false);
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));

        assertThrows(OAuth2AuthenticationException.class, () -> service.loadUser(request));

        assertFalse(user.isEmailVerified());
        verify(userRepository, never()).save(any());
    }

    @Test
    void refusesToLinkAnAccountWithoutAnExplicitVerifiedFlag() {
        GoogleOidcUserService service = serviceFor(googleUser("sam@example.com", true));
        ApplicationUser user = new ApplicationUser();
        user.setUsername("sam");
        user.setEmail("sam@example.com");
        user.setRole(Role.CUSTOMER);
        user.setEmailVerified(null);
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));

        assertThrows(OAuth2AuthenticationException.class, () -> service.loadUser(request));

        assertNull(user.getEmailVerified());
        verify(userRepository, never()).save(any());
    }

    private static OidcUser googleUser(String email, boolean verified) {
        Instant now = Instant.now();
        Map<String, Object> claims = Map.of(
                "sub", "google-subject",
                "email", email,
                "email_verified", verified,
                "name", "Sam User");
        OidcIdToken idToken = new OidcIdToken("test-token", now, now.plusSeconds(300), claims);
        OidcUserInfo userInfo = new OidcUserInfo(claims);
        return new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("SCOPE_openid")), idToken, userInfo);
    }

    private GoogleOidcUserService serviceFor(OidcUser googleUser) {
        OAuth2UserService<OidcUserRequest, OidcUser> delegate = ignored -> googleUser;
        return new GoogleOidcUserService(userRepository, delegate);
    }
}

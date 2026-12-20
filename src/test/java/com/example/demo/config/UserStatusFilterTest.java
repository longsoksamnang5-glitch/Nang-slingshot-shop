package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserStatusFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void disabledUserIsLoggedOutOnTheirNextRequest() throws Exception {
        ApplicationUserRepository repository = mock(ApplicationUserRepository.class);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("staff");
        user.setRole(Role.STAFF);
        user.setEnabled(false);
        when(repository.findByUsername("staff")).thenReturn(Optional.of(user));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/admin/dashboard");
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("staff", "",
                        List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));

        new UserStatusFilter(repository).doFilter(request, response, new MockFilterChain());

        assertTrue(session.isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void unverifiedUserIsLoggedOutWithoutDiscardingThePendingVerificationSession() throws Exception {
        ApplicationUserRepository repository = mock(ApplicationUserRepository.class);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("new-user");
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user.setEmailVerified(false);
        when(repository.findByUsername("new-user")).thenReturn(Optional.of(user));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/account");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("pending-verification", "new-user");
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("new-user", "",
                        List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"))));

        new UserStatusFilter(repository).doFilter(request, response, new MockFilterChain());

        assertFalse(session.isInvalid());
        assertEquals("new-user", session.getAttribute("pending-verification"));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}

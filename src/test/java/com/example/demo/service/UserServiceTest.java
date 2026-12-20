package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.dto.UserEditForm;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private ApplicationUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditService auditService;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, passwordEncoder, auditService);
    }

    @Test
    void administratorCannotDisableTheirOwnAccount() {
        ApplicationUser admin = admin(1L, "admin");
        when(userRepository.lockEnabledAdmins()).thenReturn(List.of(admin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(BusinessException.class, () -> userService.setEnabled(1L, false, "ADMIN"));

        verify(userRepository, never()).save(any());
    }

    @Test
    void administratorCannotDemoteTheirOwnAccount() {
        ApplicationUser admin = admin(1L, "admin");
        when(userRepository.lockEnabledAdmins()).thenReturn(List.of(admin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        UserEditForm form = editForm(Role.STAFF);

        assertThrows(BusinessException.class, () -> userService.update(1L, form, "admin"));

        verify(userRepository, never()).save(any());
    }

    @Test
    void theOnlyActiveAdministratorCannotBeDisabledOrDemoted() {
        ApplicationUser admin = admin(1L, "admin");
        when(userRepository.lockEnabledAdmins()).thenReturn(List.of(admin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(BusinessException.class, () -> userService.setEnabled(1L, false, "staff"));
        assertThrows(BusinessException.class, () -> userService.update(1L, editForm(Role.STAFF), "staff"));

        verify(userRepository, never()).save(any());
    }

    @Test
    void administratorCanDemoteAnotherAdminWhenAnActiveAdminWillRemain() {
        ApplicationUser target = admin(1L, "target");
        ApplicationUser remainingAdmin = admin(2L, "admin");
        when(userRepository.lockEnabledAdmins()).thenReturn(List.of(target, remainingAdmin));
        when(userRepository.findById(1L)).thenReturn(Optional.of(target));

        userService.update(1L, editForm(Role.STAFF), "admin");

        assertEquals(Role.STAFF, target.getRole());
        verify(userRepository).save(target);
    }

    private static ApplicationUser admin(Long id, String username) {
        ApplicationUser user = new ApplicationUser();
        user.setId(id);
        user.setUsername(username);
        user.setFullName(username);
        user.setRole(Role.ADMIN);
        user.setEnabled(true);
        return user;
    }

    private static UserEditForm editForm(Role role) {
        UserEditForm form = new UserEditForm();
        form.setFullName("Updated name");
        form.setRole(role);
        return form;
    }
}

package com.example.demo.Controller;

import com.example.demo.dto.RegisterForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;

import java.security.Principal;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegisterControllerTest {

    @Mock
    private AccountService accountService;

    private final RegisterForm form = validForm();

    @Test
    void successfulRegistrationGoesDirectlyToPasswordLogin() {
        when(accountService.usernameTaken("sam")).thenReturn(false);
        BindingResult bindingResult = bindingResult();

        String view = new RegisterController(accountService)
                .register(form, bindingResult, null, new ExtendedModelMap());

        assertEquals("redirect:/login?registered", view);
        verify(accountService).register(form);
    }

    @Test
    void duplicateUsernameIsRejectedOnTheRegistrationForm() {
        when(accountService.usernameTaken("sam")).thenReturn(true);
        BindingResult bindingResult = bindingResult();

        String view = new RegisterController(accountService)
                .register(form, bindingResult, null, new ExtendedModelMap());

        assertEquals("shop/register", view);
        assertTrue(bindingResult.hasFieldErrors("username"));
        verify(accountService, never()).register(any());
    }

    @Test
    void duplicateEmailBusinessErrorStaysOnTheRegistrationForm() {
        when(accountService.usernameTaken("sam")).thenReturn(false);
        doThrow(new BusinessException("This email is already registered"))
                .when(accountService).register(form);
        BindingResult bindingResult = bindingResult();

        String view = new RegisterController(accountService)
                .register(form, bindingResult, null, new ExtendedModelMap());

        assertEquals("shop/register", view);
        assertTrue(bindingResult.hasGlobalErrors());
    }

    @Test
    void authenticatedVisitorCannotCreateAnotherAccount() {
        Principal principal = () -> "sam";

        String view = new RegisterController(accountService)
                .register(form, bindingResult(), principal, new ExtendedModelMap());

        assertEquals("redirect:/", view);
        verifyNoInteractions(accountService);
    }

    private BindingResult bindingResult() {
        return new BeanPropertyBindingResult(form, "form");
    }

    private static RegisterForm validForm() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Sam User");
        form.setUsername("sam");
        form.setEmail("sam@example.com");
        form.setPhone("012345678");
        form.setPassword("Password123");
        form.setConfirmPassword("Password123");
        return form;
    }
}

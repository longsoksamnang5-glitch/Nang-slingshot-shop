package com.example.demo.Controller;

import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.config.OtpAwareRememberMeServices;
import com.example.demo.service.CartService;
import com.example.demo.service.EmailVerificationService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.util.LinkedMultiValueMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class AuthControllerTest {

    @Test
    void loginMapsQueryFlagsToModelAttributes() {
        AuthController controller = new AuthController(
                mock(EmailVerificationService.class),
                mock(ApplicationUserRepository.class),
                mock(CartService.class),
                mock(OtpAwareRememberMeServices.class));
        LinkedMultiValueMap<String, String> requestParams = new LinkedMultiValueMap<>();
        requestParams.add("error", "");
        requestParams.add("emailVerified", "");
        requestParams.add("passwordReset", "");
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.login("/auctions/42", requestParams, new MockHttpSession(), model);

        assertEquals("login", view);
        assertTrue((Boolean) model.getAttribute("loginError"));
        assertFalse((Boolean) model.getAttribute("loginLocked"));
        assertTrue((Boolean) model.getAttribute("emailVerified"));
        assertTrue((Boolean) model.getAttribute("passwordReset"));
        assertTrue((Boolean) model.getAttribute("passwordPanelOpen"));
        assertEquals("/auctions/42", model.getAttribute("continuePath"));
    }
}

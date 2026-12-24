package com.example.demo.Controller;

import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.util.LinkedMultiValueMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthControllerTest {

    @Test
    void loginMapsQueryFlagsToModelAttributes() {
        AuthController controller = new AuthController();
        LinkedMultiValueMap<String, String> requestParams = new LinkedMultiValueMap<>();
        requestParams.add("error", "");
        requestParams.add("passwordReset", "");
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.login(requestParams, model);

        assertEquals("login", view);
        assertTrue((Boolean) model.getAttribute("loginError"));
        assertFalse((Boolean) model.getAttribute("loginLocked"));
        assertTrue((Boolean) model.getAttribute("passwordReset"));
        assertFalse(model.containsAttribute("emailVerified"));
    }
}

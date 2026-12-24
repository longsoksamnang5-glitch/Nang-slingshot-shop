package com.example.demo.Controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthController {

    @Value("${app.google.enabled:false}")
    private boolean googleLoginEnabled;

    @GetMapping("/login")
    public String login(@RequestParam MultiValueMap<String, String> requestParams,
                        Model model) {
        model.addAttribute("googleLoginEnabled", googleLoginEnabled);
        model.addAttribute("loginError", requestParams.containsKey("error"));
        model.addAttribute("loginLocked", requestParams.containsKey("locked"));
        model.addAttribute("loggedOut", requestParams.containsKey("logout"));
        model.addAttribute("registered", requestParams.containsKey("registered"));
        model.addAttribute("googleError", requestParams.containsKey("googleError"));
        model.addAttribute("passwordReset", requestParams.containsKey("passwordReset"));
        return "login";
    }
}

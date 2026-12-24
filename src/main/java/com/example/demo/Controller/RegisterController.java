package com.example.demo.Controller;

import com.example.demo.dto.RegisterForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.security.Principal;

@Controller
public class RegisterController {

    private final AccountService accountService;

    public RegisterController(AccountService accountService) {
        this.accountService = accountService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        // Trim the text fields, but never the passwords
        StringTrimmerEditor trimmer = new StringTrimmerEditor(true);
        for (String field : new String[]{"fullName", "username", "email", "phone", "address"}) {
            binder.registerCustomEditor(String.class, field, trimmer);
        }
    }

    @GetMapping("/register")
    public String page(Principal principal,
                       @RequestParam(name = "rateLimited", defaultValue = "false") boolean rateLimited,
                       Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        model.addAttribute("form", new RegisterForm());
        model.addAttribute("registrationRateLimited", rateLimited);
        return "shop/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result,
                           Principal principal, Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        if (!result.hasErrors()) {
            if (!form.getPassword().equals(form.getConfirmPassword())) {
                result.rejectValue("confirmPassword", "mismatch", "The passwords do not match");
            } else if (accountService.usernameTaken(form.getUsername())) {
                result.rejectValue("username", "taken", "This username is already taken");
            } else {
                try {
                    accountService.register(form);
                    return "redirect:/login?registered";
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                } catch (DataIntegrityViolationException e) {
                    result.rejectValue("username", "taken", "This username is already taken");
                }
            }
        }
        return "shop/register";
    }
}
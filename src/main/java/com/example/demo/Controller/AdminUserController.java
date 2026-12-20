package com.example.demo.Controller;

import com.example.demo.dto.PasswordForm;
import com.example.demo.dto.UserEditForm;
import com.example.demo.dto.UserForm;
import com.example.demo.dto.UserListItem;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {

    private static final int PAGE_SIZE = 15;
    private static final String BUSY_MESSAGE = "The accounts were changed at the same time. Please try again.";

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    /** Trim the name fields, but never a password. */
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        StringTrimmerEditor trimmer = new StringTrimmerEditor(true);
        binder.registerCustomEditor(String.class, "username", trimmer);
        binder.registerCustomEditor(String.class, "fullName", trimmer);
    }

    // ------------------------------------------------------------------- list

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Role role,
                       @RequestParam(defaultValue = "0") int page,
                       Model model, Principal principal) {
        model.addAttribute("users", userService.search(keyword, role, page, PAGE_SIZE, principal.getName()));
        model.addAttribute("roles", Role.values());
        model.addAttribute("keyword", keyword);
        model.addAttribute("role", role);
        return "admin/users/list";
    }

    // ----------------------------------------------------------------- create

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new UserForm());
        return createView(model);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") UserForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                userService.create(form, principal.getName());
                ra.addFlashAttribute("successMessage", "Account \"" + form.getUsername().toLowerCase() + "\" created");
                return "redirect:/admin/users";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (DataIntegrityViolationException e) {
                result.reject("business", "This username is already taken");
            }
        }
        return createView(model);
    }

    // ------------------------------------------------------------------- edit

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, Principal principal, RedirectAttributes ra) {
        try {
            UserListItem item = userService.getItem(id, principal.getName());
            if (item.role() == Role.CUSTOMER) {
                ra.addFlashAttribute("errorMessage", "Customer accounts are managed from the Customers page.");
                return "redirect:/admin/users";
            }
            UserEditForm form = new UserEditForm();
            form.setFullName(item.fullName());
            form.setRole(item.role());
            model.addAttribute("editForm", form);
            model.addAttribute("item", item);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users";
        }
        return editView(model);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("editForm") UserEditForm form,
                         BindingResult result, Model model, Principal principal, RedirectAttributes ra) {
        try {
            if (!result.hasErrors()) {
                try {
                    userService.update(id, form, principal.getName());
                    ra.addFlashAttribute("successMessage", "Account updated");
                    return "redirect:/admin/users";
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                } catch (ConcurrencyFailureException e) {
                    result.reject("business", BUSY_MESSAGE);
                }
            }
            model.addAttribute("item", userService.getItem(id, principal.getName()));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users";
        }
        return editView(model);
    }

    // ---------------------------------------------------------- enable / disable

    @PostMapping("/{id}/disable")
    public String disable(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        return changeStatus(id, false, principal, ra);
    }

    @PostMapping("/{id}/enable")
    public String enable(@PathVariable Long id, Principal principal, RedirectAttributes ra) {
        return changeStatus(id, true, principal, ra);
    }

    private String changeStatus(Long id, boolean enabled, Principal principal, RedirectAttributes ra) {
        try {
            userService.setEnabled(id, enabled, principal.getName());
            ra.addFlashAttribute("successMessage", enabled ? "Account enabled" : "Account disabled");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        } catch (ConcurrencyFailureException e) {
            ra.addFlashAttribute("errorMessage", BUSY_MESSAGE);
        }
        return "redirect:/admin/users";
    }

    // --------------------------------------------------------- reset password

    @GetMapping("/{id}/password")
    public String passwordForm(@PathVariable Long id, Model model, Principal principal, RedirectAttributes ra) {
        try {
            model.addAttribute("item", userService.getItem(id, principal.getName()));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users";
        }
        model.addAttribute("passwordForm", new PasswordForm());
        return "admin/users/password";
    }

    @PostMapping("/{id}/password")
    public String resetPassword(@PathVariable Long id, @Valid @ModelAttribute("passwordForm") PasswordForm form,
                                BindingResult result, Model model, Principal principal, RedirectAttributes ra) {
        try {
            if (!result.hasErrors()) {
                try {
                    userService.resetPassword(id, form, principal.getName());
                    ra.addFlashAttribute("successMessage", "Password changed");
                    return "redirect:/admin/users";
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                }
            }
            model.addAttribute("item", userService.getItem(id, principal.getName()));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/users";
        }
        return "admin/users/password";
    }

    // ---------------------------------------------------------------- helpers

    private String createView(Model model) {
        model.addAttribute("assignableRoles", List.of(Role.STAFF, Role.ADMIN));
        return "admin/users/form";
    }

    private String editView(Model model) {
        model.addAttribute("assignableRoles", List.of(Role.STAFF, Role.ADMIN));
        return "admin/users/edit";
    }
}
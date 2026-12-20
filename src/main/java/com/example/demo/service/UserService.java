package com.example.demo.service;

import com.example.demo.dto.PasswordForm;
import com.example.demo.dto.UserEditForm;
import com.example.demo.dto.UserForm;
import com.example.demo.dto.UserListItem;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class UserService {

    private static final Pattern PASSWORD_RULE = Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$");

    private final ApplicationUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(ApplicationUserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public Page<UserListItem> search(String keyword, Role role, int page, int size, String currentUsername) {
        String kw = keyword == null ? "" : keyword.trim();
        boolean filterRole = role != null;
        Pageable pageable = PageRequest.of(Math.max(page, 0), size, Sort.by(Sort.Direction.ASC, "id"));
        return userRepository.search(kw, filterRole, filterRole ? role : Role.STAFF, pageable)
                .map(u -> toItem(u, currentUsername));
    }

    @Transactional(readOnly = true)
    public UserListItem getItem(Long id, String currentUsername) {
        return toItem(find(id), currentUsername);
    }

    // ----------------------------------------------------------------- create

    @Transactional
    public ApplicationUser create(UserForm form, String actor) {
        Role role = form.getRole();
        if (role != Role.ADMIN && role != Role.STAFF) {
            throw new BusinessException("Choose Admin or Staff. Customers sign up in the shop.");
        }
        String username = normalize(form.getUsername());
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException("This username is already taken");
        }
        checkPassword(form.getPassword(), form.getConfirmPassword());

        ApplicationUser user = new ApplicationUser();
        user.setUsername(username);
        user.setFullName(form.getFullName().trim());
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        userRepository.saveAndFlush(user);

        auditService.log(actor, "USER_CREATED", "User", user.getId(), username + " (" + role + ")");
        return user;
    }

    // ----------------------------------------------------------------- update

    @Transactional
    public void update(Long id, UserEditForm form, String actor) {
        List<ApplicationUser> admins = userRepository.lockEnabledAdmins();   // always first
        ApplicationUser user = find(id);

        if (user.getRole() == Role.CUSTOMER) {
            throw new BusinessException("Customer accounts are managed from the Customers page.");
        }
        Role newRole = form.getRole();
        if (newRole != Role.ADMIN && newRole != Role.STAFF) {
            throw new BusinessException("Choose Admin or Staff.");
        }
        if (newRole != user.getRole()) {
            if (isSelf(user, actor)) {
                throw new BusinessException("You cannot change your own role.");
            }
            if (user.getRole() == Role.ADMIN && user.isEnabled()) {
                requireAnotherAdmin(admins, user);
            }
        }
        Role oldRole = user.getRole();
        user.setFullName(form.getFullName().trim());
        user.setRole(newRole);
        userRepository.save(user);

        auditService.log(actor, "USER_UPDATED", "User", id,
                user.getUsername() + (oldRole != newRole ? " role " + oldRole + " -> " + newRole : ""));
    }

    @Transactional
    public void setEnabled(Long id, boolean enabled, String actor) {
        List<ApplicationUser> admins = userRepository.lockEnabledAdmins();   // always first
        ApplicationUser user = find(id);

        if (user.isEnabled() == enabled) {
            throw new BusinessException("The account is already " + (enabled ? "active" : "disabled"));
        }
        if (!enabled) {
            if (isSelf(user, actor)) {
                throw new BusinessException("You cannot disable your own account.");
            }
            if (user.getRole() == Role.ADMIN) {
                requireAnotherAdmin(admins, user);
            }
        }
        user.setEnabled(enabled);
        userRepository.save(user);

        auditService.log(actor, enabled ? "USER_ENABLED" : "USER_DISABLED", "User", id, user.getUsername());
    }

    @Transactional
    public void resetPassword(Long id, PasswordForm form, String actor) {
        checkPassword(form.getNewPassword(), form.getConfirmPassword());
        ApplicationUser user = find(id);
        user.setPasswordHash(passwordEncoder.encode(form.getNewPassword()));
        userRepository.save(user);

        // The password itself is never written to the log
        auditService.log(actor, "PASSWORD_RESET", "User", id, user.getUsername());
    }

    // ---------------------------------------------------------------- helpers

    private ApplicationUser find(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new BusinessException("User not found"));
    }

    private static boolean isSelf(ApplicationUser user, String actor) {
        return user.getUsername().equalsIgnoreCase(actor);
    }

    /** The list holds every active admin. Fails when the target is the only one left. */
    private static void requireAnotherAdmin(List<ApplicationUser> activeAdmins, ApplicationUser target) {
        boolean another = activeAdmins.stream().anyMatch(a -> !a.getId().equals(target.getId()));
        if (!another) {
            throw new BusinessException("At least one active administrator must remain.");
        }
    }

    private static void checkPassword(String password, String confirm) {
        if (password == null || !password.equals(confirm)) {
            throw new BusinessException("The passwords do not match");
        }
        if (!PASSWORD_RULE.matcher(password).matches()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException("Password must be 8-72 characters with at least one letter and one number");
        }
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static UserListItem toItem(ApplicationUser u, String currentUsername) {
        return new UserListItem(u.getId(), u.getUsername(), u.getFullName(), u.getRole(), u.isEnabled(),
                u.getCreatedAt(), u.getUsername().equalsIgnoreCase(currentUsername));
    }
}
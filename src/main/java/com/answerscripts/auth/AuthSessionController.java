package com.answerscripts.auth;

import com.answerscripts.user.UserAccountService;
import com.answerscripts.user.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthSessionController {

    private final UserAccountService userAccountService;

    public AuthSessionController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping("/session")
    ResponseEntity<SessionView> session(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        UserAccountService.SessionAccount account = userAccountService.sessionAccount(authentication.getName());
        if (account == null || !account.enabled()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        UserRole role = UserRole.valueOf(account.role());
        return ResponseEntity.ok(new SessionView(
                account.username(), account.displayName(), role,
                role == UserRole.BRANCH_EXAM_CONTROLLER ? account.branchScope() : null,
                account.mustChangePassword()));
    }

    public record SessionView(
            String username,
            String displayName,
            UserRole role,
            String branchScope,
            boolean mustChangePassword) {}
}

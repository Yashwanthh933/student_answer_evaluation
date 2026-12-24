package com.answerscripts.auth;

import com.answerscripts.user.UserAccountService;
import com.answerscripts.user.UserRole;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Authenticated session details")
public class AuthSessionController {

    private final UserAccountService userAccountService;

    public AuthSessionController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @GetMapping("/session")
    @Operation(summary = "Get the current session", description = "Returns the signed-in account and role context.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Authenticated session details returned.",
                content = @Content(mediaType = "application/json", schema = @Schema(implementation = SessionView.class))),
        @ApiResponse(responseCode = "401", description = "There is no active authenticated session.")
    })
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

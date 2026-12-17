package com.answerscripts.auth;

import java.util.List;
import java.util.UUID;

import com.answerscripts.user.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BranchScopeService {

    private final JdbcTemplate jdbcTemplate;

    public BranchScopeService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public String branchForController(String username) {
        List<AccountScope> accounts = jdbcTemplate.query(
                "SELECT role, branch_scope FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> new AccountScope(rs.getString("role"), rs.getString("branch_scope")), username);
        if (accounts.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The signed-in account is not enabled.");
        }
        AccountScope account = accounts.getFirst();
        UserRole role = UserRole.valueOf(account.role());
        if (role == UserRole.EXAM_CONTROLLER) return null;
        if (role == UserRole.BRANCH_EXAM_CONTROLLER) return account.branchScope();
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "An Examination Controller account is required.");
    }

    public boolean isBranchScopedController(String username) {
        return branchForController(username) != null;
    }

    public void requireExamAccess(String username, UUID examId) {
        String branch = branchForController(username);
        if (branch == null) return;
        boolean allowed = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exams WHERE id = ? AND branch = ?)",
                Boolean.class, examId, branch));
        if (!allowed) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
    }

    public void requireExamReadAccess(String username, UUID examId) {
        List<AccountScope> accounts = jdbcTemplate.query(
                "SELECT role, branch_scope FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> new AccountScope(rs.getString("role"), rs.getString("branch_scope")), username);
        if (accounts.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The signed-in account is not enabled.");
        UserRole role = UserRole.valueOf(accounts.getFirst().role());
        if (role == UserRole.SUPER_ADMIN || role == UserRole.EXAM_CONTROLLER) return;
        if (role != UserRole.BRANCH_EXAM_CONTROLLER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "An Examination Controller account is required.");
        }
        boolean allowed = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exams WHERE id = ? AND branch = ?)",
                Boolean.class, examId, accounts.getFirst().branchScope()));
        if (!allowed) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
    }

    public void requireBranch(String username, String requestedBranch) {
        String branch = branchForController(username);
        if (branch != null && !branch.equalsIgnoreCase(requestedBranch == null ? "" : requestedBranch.trim())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This account can manage only its assigned branch.");
        }
    }

    private record AccountScope(String role, String branchScope) {}
}

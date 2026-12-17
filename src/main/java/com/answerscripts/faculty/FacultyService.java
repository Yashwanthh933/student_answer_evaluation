package com.answerscripts.faculty;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.csv.CsvParser;
import com.answerscripts.csv.CsvParser.CsvRow;
import com.answerscripts.user.UserRole;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FacultyService {

    private static final int MAX_FILE_BYTES = 15 * 1024 * 1024;
    private static final int MAXIMUM_NAME_LENGTH = 200;
    private static final int MAXIMUM_DEPARTMENT_LENGTH = 80;

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final BranchScopeService branchScopeService;

    public FacultyService(
            JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder, BranchScopeService branchScopeService) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.branchScopeService = branchScopeService;
    }

    @Transactional
    public FacultyImportResult importCsv(String actorUsername, MultipartFile file) {
        String branch = branchScopeService.branchForController(actorUsername);
        if (branch == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Faculty imports require a Branch Examination Controller account.");
        }
        if (file == null || file.isEmpty()) throw badRequest("Choose a non-empty CSV file.");
        if (file.getSize() > MAX_FILE_BYTES) throw badRequest("The CSV file must be 15 MB or smaller.");
        if (file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw badRequest("Choose a CSV file.");
        }

        List<CsvRow> rows;
        try {
            rows = CsvParser.parse(decodeUtf8(file));
        } catch (IllegalArgumentException exception) {
            throw badRequest(exception.getMessage());
        }
        if (rows.size() < 2) throw badRequest("The CSV must contain a header and at least one faculty row.");

        Map<String, Integer> headers = headerIndexes(rows.getFirst());
        int usernameIndex = requiredColumn(headers, "username");
        int nameIndex = requiredColumn(headers, "display_name");
        int departmentIndex = requiredColumn(headers, "department");
        if (Set.of(usernameIndex, nameIndex, departmentIndex).size() != 3) {
            throw badRequest("The username, display_name, and department fields must use separate columns.");
        }

        List<FacultyRowResult> results = new ArrayList<>();
        List<TemporaryCredential> credentials = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        UUID actorId = enabledUserId(actorUsername);
        for (CsvRow row : rows.subList(1, rows.size())) {
            if (row.values().stream().allMatch(String::isBlank)) continue;
            String username = value(row, usernameIndex).trim();
            String displayName = value(row, nameIndex).trim();
            String department = value(row, departmentIndex).trim();
            String problem = validate(username, displayName, department);
            if (problem == null && !seen.add(username)) problem = "This username appears more than once in the CSV.";
            if (problem != null) {
                results.add(new FacultyRowResult(row.lineNumber(), username, FacultyImportStatus.REJECTED, problem));
                continue;
            }
            Account account = findAccount(username, true);
            if (account != null && !account.role().equals(UserRole.FACULTY.name())) {
                results.add(new FacultyRowResult(row.lineNumber(), username, FacultyImportStatus.REJECTED,
                        "This username belongs to a non-Faculty account."));
                continue;
            }

            boolean created = account == null;
            String temporaryPassword = null;
            UUID facultyId;
            if (created) {
                temporaryPassword = UUID.randomUUID().toString().replace("-", "");
                List<UUID> inserted = jdbcTemplate.query("""
                        INSERT INTO users (username, display_name, password_hash, role, enabled,
                                           must_change_password, created_by)
                        VALUES (?, ?, ?, ?, TRUE, TRUE, ?)
                        ON CONFLICT (username) DO NOTHING
                        RETURNING id
                        """, (rs, rowNumber) -> rs.getObject("id", UUID.class), username, displayName,
                        passwordEncoder.encode(temporaryPassword), UserRole.FACULTY.name(), actorId);
                if (inserted.isEmpty()) {
                    account = findAccount(username, true);
                    if (account == null || !account.role().equals(UserRole.FACULTY.name())) {
                        results.add(new FacultyRowResult(row.lineNumber(), username, FacultyImportStatus.REJECTED,
                                "This username is already in use."));
                        continue;
                    }
                    created = false;
                    temporaryPassword = null;
                    facultyId = account.id();
                } else {
                    facultyId = inserted.getFirst();
                }
            } else {
                facultyId = account.id();
            }

            SharedProfile sharedProfile = sharedProfile(facultyId, branch);
            if (sharedProfile.assignedElsewhere()
                    && (!displayName.equals(sharedProfile.displayName())
                        || !department.equals(sharedProfile.department()))) {
                results.add(new FacultyRowResult(row.lineNumber(), username, FacultyImportStatus.REJECTED,
                        "This faculty profile is also assigned to another branch; shared details cannot be changed here."));
                continue;
            }
            if (!created && !sharedProfile.assignedElsewhere()) {
                jdbcTemplate.update("UPDATE users SET display_name = ? WHERE id = ?", displayName, facultyId);
            }
            if (!sharedProfile.assignedElsewhere()) {
                jdbcTemplate.update("""
                        INSERT INTO faculty_profiles (user_id, primary_department, created_by)
                        VALUES (?, ?, ?)
                        ON CONFLICT (user_id) DO UPDATE
                        SET primary_department = EXCLUDED.primary_department,
                            updated_at = CURRENT_TIMESTAMP
                        """, facultyId, department, actorId);
            }
            jdbcTemplate.update("""
                    INSERT INTO faculty_branches (faculty_user_id, branch, created_by)
                    VALUES (?, ?, ?)
                    ON CONFLICT (faculty_user_id, branch) DO NOTHING
                    """, facultyId, branch, actorId);
            jdbcTemplate.update("""
                    INSERT INTO user_management_audit (id, actor_user_id, action, target_username)
                    VALUES (?, ?, ?, ?)
                    """, UUID.randomUUID(), actorId,
                    created ? "FACULTY_ACCOUNT_IMPORTED" : "FACULTY_PROFILE_UPDATED", username);
            results.add(new FacultyRowResult(row.lineNumber(), username,
                    created ? FacultyImportStatus.CREATED : FacultyImportStatus.UPDATED, null));
            if (temporaryPassword != null) credentials.add(new TemporaryCredential(username, temporaryPassword));
        }
        return new FacultyImportResult(branch, List.copyOf(results), List.copyOf(credentials));
    }

    public List<FacultyView> list(String username) {
        String branch = branchScopeService.branchForController(username);
        if (branch == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Faculty profiles are available to Branch Examination Controllers.");
        }
        return jdbcTemplate.query("""
                SELECT faculty.username, faculty.display_name, profile.primary_department, faculty.enabled,
                       faculty.must_change_password, branch.created_at
                FROM faculty_branches branch
                JOIN faculty_profiles profile ON profile.user_id = branch.faculty_user_id
                JOIN users faculty ON faculty.id = branch.faculty_user_id
                WHERE branch.branch = ? AND faculty.role = 'FACULTY'
                ORDER BY faculty.display_name, faculty.username
                """, (rs, row) -> new FacultyView(rs.getString("username"), rs.getString("display_name"),
                rs.getString("primary_department"), rs.getBoolean("enabled"),
                rs.getBoolean("must_change_password"), rs.getTimestamp("created_at").toInstant().toString()), branch);
    }

    private Account findAccount(String username, boolean lock) {
        String suffix = lock ? " FOR UPDATE" : "";
        List<Account> accounts = jdbcTemplate.query("SELECT id, role FROM users WHERE username = ?" + suffix,
                (rs, row) -> new Account(rs.getObject("id", UUID.class), rs.getString("role")), username);
        return accounts.isEmpty() ? null : accounts.getFirst();
    }

    private UUID enabledUserId(String username) {
        List<UUID> ids = jdbcTemplate.query("SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The signed-in account is not enabled.");
        return ids.getFirst();
    }

    private SharedProfile sharedProfile(UUID facultyId, String branch) {
        return jdbcTemplate.queryForObject("""
                SELECT faculty.display_name, profile.primary_department,
                       EXISTS (SELECT 1 FROM faculty_branches link
                               WHERE link.faculty_user_id = faculty.id AND link.branch <> ?) AS assigned_elsewhere
                FROM users faculty
                LEFT JOIN faculty_profiles profile ON profile.user_id = faculty.id
                WHERE faculty.id = ?
                """, (rs, row) -> new SharedProfile(rs.getString("display_name"),
                rs.getString("primary_department"), rs.getBoolean("assigned_elsewhere")), branch, facultyId);
    }

    private static Map<String, Integer> headerIndexes(CsvRow header) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int index = 0; index < header.values().size(); index++) {
            String value = header.values().get(index).trim();
            if (index == 0 && value.startsWith("\uFEFF")) value = value.substring(1);
            String key = value.toLowerCase(Locale.ROOT);
            if (indexes.putIfAbsent(key, index) != null) throw badRequest("The CSV has duplicate column headings.");
        }
        return indexes;
    }

    private static int requiredColumn(Map<String, Integer> headers, String name) {
        Integer index = headers.get(name);
        if (index == null) throw badRequest("The CSV is missing the required '" + name + "' column.");
        return index;
    }

    private static String value(CsvRow row, int index) {
        return index < row.values().size() ? row.values().get(index) : "";
    }

    private static String validate(String username, String displayName, String department) {
        if (username.isEmpty() || username.length() > 100) return "Username is required and must be at most 100 characters.";
        if (displayName.isEmpty() || displayName.length() > MAXIMUM_NAME_LENGTH) {
            return "Display name is required and must be at most 200 characters.";
        }
        if (department.isEmpty() || department.length() > MAXIMUM_DEPARTMENT_LENGTH) {
            return "Department is required and must be at most 80 characters.";
        }
        return null;
    }

    private static String decodeUtf8(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException exception) {
            throw badRequest("The CSV must be saved as UTF-8.");
        } catch (IOException exception) {
            throw badRequest("Could not read the uploaded CSV file.");
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record Account(UUID id, String role) {}
    private record SharedProfile(String displayName, String department, boolean assignedElsewhere) {}

    public record FacultyView(String username, String displayName, String primaryDepartment,
                              boolean enabled, boolean mustChangePassword, String addedToBranchAt) {}

    public enum FacultyImportStatus { CREATED, UPDATED, REJECTED }

    public record FacultyRowResult(int lineNumber, String username, FacultyImportStatus status, String message) {}

    public record TemporaryCredential(String username, String temporaryPassword) {}

    public record FacultyImportResult(String branch, List<FacultyRowResult> rows,
                                      List<TemporaryCredential> temporaryCredentials) {}
}

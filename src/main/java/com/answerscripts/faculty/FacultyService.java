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
import java.util.regex.Pattern;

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
    private static final int MAXIMUM_DESIGNATION_LENGTH = 120;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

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
        int nameIndex = requiredColumn(headers, "name");
        int emailIndex = requiredColumn(headers, "email");
        Integer designationIndex = headers.get("designation");
        if (nameIndex == emailIndex) {
            throw badRequest("The name and email fields must use separate columns.");
        }

        List<FacultyRowResult> results = new ArrayList<>();
        List<TemporaryCredential> credentials = new ArrayList<>();
        Set<String> seenEmails = new HashSet<>();
        UUID actorId = enabledUserId(actorUsername);
        for (CsvRow row : rows.subList(1, rows.size())) {
            if (row.values().stream().allMatch(String::isBlank)) continue;
            String displayName = value(row, nameIndex).trim();
            String email = optionalValue(row, emailIndex);
            if (email != null) email = email.toLowerCase(Locale.ROOT);
            String designation = optionalValue(row, designationIndex);
            String problem = validate(displayName, email, designation);
            if (problem == null && !seenEmails.add(email)) {
                problem = "This email address appears more than once in the CSV.";
            }
            if (problem != null) {
                results.add(new FacultyRowResult(row.lineNumber(), "", FacultyImportStatus.REJECTED, problem));
                continue;
            }
            Account account = findFacultyByEmail(email);
            if (account != null && !account.role().equals(UserRole.FACULTY.name())) {
                results.add(new FacultyRowResult(row.lineNumber(), account.username(), FacultyImportStatus.REJECTED,
                        "This email address belongs to a non-Faculty account."));
                continue;
            }
            if (emailConflictsWithUsername(email, account == null ? null : account.id())) {
                results.add(new FacultyRowResult(row.lineNumber(), account == null ? "" : account.username(),
                        FacultyImportStatus.REJECTED,
                        "This email address conflicts with another account's username."));
                continue;
            }

            boolean created = account == null;
            String temporaryPassword = null;
            UUID facultyId;
            if (created) {
                temporaryPassword = UUID.randomUUID().toString().replace("-", "");
                account = insertFacultyAccount(email, displayName, temporaryPassword, actorId);
            }
            facultyId = account.id();
            String username = account.username();

            SharedProfile sharedProfile = sharedProfile(facultyId, branch);
            if (sharedProfile.assignedElsewhere()
                    && (!displayName.equals(sharedProfile.displayName())
                        || (email != null && !email.equals(sharedProfile.email()))
                        || (designation != null && !designation.equals(sharedProfile.designation())))) {
                results.add(new FacultyRowResult(row.lineNumber(), username, FacultyImportStatus.REJECTED,
                        "This faculty profile is also assigned to another branch; shared details cannot be changed here."));
                continue;
            }
            if (!created && !sharedProfile.assignedElsewhere()) {
                jdbcTemplate.update("UPDATE users SET display_name = ? WHERE id = ?", displayName, facultyId);
            }
            if (!sharedProfile.assignedElsewhere()) {
                String savedEmail = email == null ? sharedProfile.email() : email;
                String savedDesignation = designation == null ? sharedProfile.designation() : designation;
                String savedDepartment = sharedProfile.department() == null ? branch : sharedProfile.department();
                jdbcTemplate.update("""
                        INSERT INTO faculty_profiles (user_id, primary_department, email, designation, created_by)
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT (user_id) DO UPDATE
                        SET primary_department = EXCLUDED.primary_department,
                            email = EXCLUDED.email,
                            designation = EXCLUDED.designation,
                            updated_at = CURRENT_TIMESTAMP
                        """, facultyId, savedDepartment, savedEmail, savedDesignation, actorId);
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
            if (temporaryPassword != null) {
                credentials.add(new TemporaryCredential(username, email, temporaryPassword));
            }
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
                SELECT faculty.username, faculty.display_name, profile.primary_department,
                       profile.email, profile.designation, branch.branch, faculty.enabled,
                       faculty.must_change_password, branch.created_at
                FROM faculty_branches branch
                JOIN faculty_profiles profile ON profile.user_id = branch.faculty_user_id
                JOIN users faculty ON faculty.id = branch.faculty_user_id
                WHERE branch.branch = ? AND faculty.role = 'FACULTY'
                ORDER BY faculty.display_name, faculty.username
                """, (rs, row) -> new FacultyView(rs.getString("username"), rs.getString("display_name"),
                rs.getString("primary_department"), rs.getString("email"), rs.getString("designation"),
                rs.getString("branch"), rs.getBoolean("enabled"),
                rs.getBoolean("enabled") ? FacultyStatus.ACTIVE : FacultyStatus.INACTIVE,
                rs.getBoolean("must_change_password"),
                rs.getTimestamp("created_at").toInstant().toString()), branch);
    }

    private Account findFacultyByEmail(String email) {
        List<Account> accounts = jdbcTemplate.query("""
                SELECT faculty.id, faculty.username, faculty.role
                FROM faculty_profiles profile
                JOIN users faculty ON faculty.id = profile.user_id
                WHERE LOWER(profile.email) = ?
                FOR UPDATE OF faculty
                """, (rs, row) -> new Account(
                rs.getObject("id", UUID.class), rs.getString("username"), rs.getString("role")), email);
        return accounts.isEmpty() ? null : accounts.getFirst();
    }

    private boolean emailConflictsWithUsername(String email, UUID currentFacultyId) {
        Boolean conflict;
        if (currentFacultyId == null) {
            conflict = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM users WHERE LOWER(username) = LOWER(?))",
                    Boolean.class, email);
        } else {
            conflict = jdbcTemplate.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM users
                                   WHERE LOWER(username) = LOWER(?) AND id <> ?)
                    """, Boolean.class, email, currentFacultyId);
        }
        return Boolean.TRUE.equals(conflict);
    }

    private Account insertFacultyAccount(String email, String displayName, String temporaryPassword, UUID actorId) {
        String baseUsername = generatedUsernameBase(email);
        for (int suffix = 1; suffix <= 1000; suffix++) {
            String username = suffix == 1 ? baseUsername : baseUsername + "_" + suffix;
            List<UUID> inserted = jdbcTemplate.query("""
                    INSERT INTO users (username, display_name, password_hash, role, enabled,
                                       must_change_password, created_by)
                    VALUES (?, ?, ?, ?, TRUE, TRUE, ?)
                    ON CONFLICT (username) DO NOTHING
                    RETURNING id
                    """, (rs, rowNumber) -> rs.getObject("id", UUID.class), username, displayName,
                    passwordEncoder.encode(temporaryPassword), UserRole.FACULTY.name(), actorId);
            if (!inserted.isEmpty()) return new Account(inserted.getFirst(), username, UserRole.FACULTY.name());
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Could not generate a unique username for this faculty member.");
    }

    private static String generatedUsernameBase(String email) {
        String localPart = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT);
        String safeLocalPart = localPart.replaceAll("[^a-z0-9._-]", "_")
                .replaceAll("^[._-]+|[._-]+$", "");
        if (safeLocalPart.isBlank()) safeLocalPart = "member";
        String base = "faculty_" + safeLocalPart;
        return base.length() <= 90 ? base : base.substring(0, 90);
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
                SELECT faculty.display_name, profile.primary_department, profile.email, profile.designation,
                       EXISTS (SELECT 1 FROM faculty_branches link
                               WHERE link.faculty_user_id = faculty.id AND link.branch <> ?) AS assigned_elsewhere
                FROM users faculty
                LEFT JOIN faculty_profiles profile ON profile.user_id = faculty.id
                WHERE faculty.id = ?
                """, (rs, row) -> new SharedProfile(rs.getString("display_name"),
                rs.getString("primary_department"), rs.getString("email"), rs.getString("designation"),
                rs.getBoolean("assigned_elsewhere")), branch, facultyId);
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

    private static String optionalValue(CsvRow row, Integer index) {
        if (index == null) return null;
        String value = value(row, index).trim();
        return value.isEmpty() ? null : value;
    }

    private static String validate(String displayName, String email, String designation) {
        if (displayName.isEmpty() || displayName.length() > MAXIMUM_NAME_LENGTH) {
            return "Faculty name is required and must be at most 200 characters.";
        }
        if (email == null || email.length() > 254 || !EMAIL_PATTERN.matcher(email).matches()) {
            return "Email must be a valid address of at most 254 characters.";
        }
        if (designation != null && designation.length() > MAXIMUM_DESIGNATION_LENGTH) {
            return "Designation must be at most 120 characters.";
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

    private record Account(UUID id, String username, String role) {}
    private record SharedProfile(
            String displayName, String department, String email, String designation, boolean assignedElsewhere) {}

    public record FacultyView(
            String username, String displayName, String primaryDepartment, String email, String designation,
            String branch, boolean enabled, FacultyStatus status, boolean mustChangePassword,
            String addedToBranchAt) {}

    public enum FacultyStatus { ACTIVE, INACTIVE }
    public enum FacultyImportStatus { CREATED, UPDATED, REJECTED }

    public record FacultyRowResult(int lineNumber, String username, FacultyImportStatus status, String message) {}

    public record TemporaryCredential(String username, String email, String temporaryPassword) {}

    public record FacultyImportResult(String branch, List<FacultyRowResult> rows,
                                      List<TemporaryCredential> temporaryCredentials) {}
}

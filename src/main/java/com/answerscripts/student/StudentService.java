package com.answerscripts.student;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.answerscripts.csv.CsvParser;
import com.answerscripts.csv.CsvParser.CsvRow;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.answerscripts.auth.BranchScopeService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentService {

    private static final int MAX_FILE_BYTES = 15 * 1024 * 1024;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Path columnsFile;
    private final Path referenceDataFile;
    private final BranchScopeService branchScopeService;

    public StudentService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            BranchScopeService branchScopeService,
            @Value("${app.student-list.columns-file:./config/student-list-columns.json}") String columnsFile,
            @Value("${app.exam.reference-data-file:./config/reference-data.json}") String referenceDataFile) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.branchScopeService = branchScopeService;
        this.columnsFile = Path.of(columnsFile);
        this.referenceDataFile = Path.of(referenceDataFile);
    }

    @Transactional
    public synchronized StudentImportView importCsv(String username, MultipartFile file) {
        String branchScope = branchScopeService.branchForController(username);
        if (file == null || file.isEmpty()) throw badRequest("Choose a non-empty CSV file.");
        if (file.getSize() > MAX_FILE_BYTES) throw badRequest("The CSV file must be 15 MB or smaller.");
        String sourceFilename = displayFilename(file.getOriginalFilename());
        if (!sourceFilename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw badRequest("Choose a CSV file. Export Excel files as CSV before uploading.");
        }

        String csv = decodeUtf8(file);
        List<CsvRow> rows;
        try {
            rows = CsvParser.parse(csv);
        } catch (IllegalArgumentException exception) {
            throw badRequest(exception.getMessage());
        }
        if (rows.size() < 2) throw badRequest("The CSV must contain a header and at least one student row.");

        ColumnMapping mapping = loadColumnMapping();
        List<String> headers = cleanHeaders(rows.get(0).values());
        Map<String, Integer> headerIndexes = headerIndexes(headers);
        int rollIndex = findColumn(mapping.rollNumber(), "roll number", headerIndexes, true, "roll no");
        int branchIndex = findColumn(mapping.branch(), "branch", headerIndexes, true);
        int yearIndex = findColumn(mapping.year(), "year", headerIndexes, false, "year of study");
        int sectionIndex = findColumn(mapping.section(), "section", headerIndexes, false);
        int nameIndex = findColumn(mapping.name(), "name", headerIndexes, false, "student name");
        int regulationIndex = findColumn(mapping.regulation(), "regulation", headerIndexes, false);
        requireDistinctIndexes(rollIndex, branchIndex, yearIndex, sectionIndex, nameIndex, regulationIndex);

        Map<String, String> branches = configuredBranches();
        List<CsvRow> dataRows = rows.subList(1, rows.size());
        Map<String, Integer> rollCounts = rollNumberCounts(dataRows, rollIndex);
        MutableResult result = new MutableResult();
        UUID importerId = userId(username);

        for (CsvRow row : dataRows) {
            if (isBlankRow(row.values())) continue;
            if (row.values().size() != headers.size()) {
                result.reject(row.lineNumber(), "The number of fields does not match the header.", "");
                continue;
            }
            String rollNumber = normalizeRollNumber(valueAt(row, rollIndex));
            if (rollNumber.isEmpty()) {
                result.reject(row.lineNumber(), "Roll number is required.", rollNumber);
                continue;
            }
            if (rollCounts.getOrDefault(rollNumber, 0) > 1) {
                result.reject(row.lineNumber(), "This roll number appears more than once in the CSV.", rollNumber);
                continue;
            }
            StudentData student;
            try {
                student = parseStudent(row, rollNumber, branchIndex, yearIndex, sectionIndex, nameIndex, regulationIndex,
                        branches, branchScope);
            } catch (IllegalArgumentException exception) {
                result.reject(row.lineNumber(), exception.getMessage(), rollNumber);
                continue;
            }
            saveStudent(row.lineNumber(), student, importerId, result);
        }

        StudentImportResult importResult = result.toResult();
        UUID importId = UUID.randomUUID();
        try {
            jdbcTemplate.update("""
                    INSERT INTO student_imports
                        (id, uploaded_by, source_filename, branch_scope, added_count, updated_count, unchanged_count,
                         rejected_count, result_json)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                    """, importId, importerId, sourceFilename, branchScope, importResult.addedCount(),
                    importResult.updatedCount(), importResult.unchangedCount(), importResult.rejectedCount(),
                    objectMapper.writeValueAsString(importResult));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not save the student import summary.", exception);
        }
        return findImport(importId, branchScope);
    }

    public StudentListView listStudents(String username, String search) {
        String branchScope = branchScopeService.branchForController(username);
        long totalCount = branchScope == null
                ? jdbcTemplate.queryForObject("SELECT COUNT(*) FROM students", Long.class)
                : jdbcTemplate.queryForObject("SELECT COUNT(*) FROM students WHERE branch = ?", Long.class, branchScope);
        String normalizedSearch = search == null ? "" : normalizeRollNumber(search);
        List<StudentView> students;
        if (normalizedSearch.isEmpty()) {
            students = branchScope == null
                    ? queryStudents("SELECT id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at "
                            + "FROM students ORDER BY roll_number")
                    : jdbcTemplate.query("SELECT id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at "
                                    + "FROM students WHERE branch = ? ORDER BY roll_number",
                            (rs, row) -> studentView(rs), branchScope);
        } else {
            students = branchScope == null ? jdbcTemplate.query("""
                    SELECT id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at
                    FROM students WHERE POSITION(? IN roll_number) > 0
                    ORDER BY roll_number
                    """, (rs, row) -> studentView(rs), normalizedSearch)
                    : jdbcTemplate.query("""
                    SELECT id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at
                    FROM students WHERE branch = ? AND POSITION(? IN roll_number) > 0
                    ORDER BY roll_number
                    """, (rs, row) -> studentView(rs), branchScope, normalizedSearch);
        }
        return new StudentListView(totalCount, students);
    }

    public List<StudentImportView> listImports(String username) {
        String branchScope = branchScopeService.branchForController(username);
        return jdbcTemplate.query("""
                SELECT i.id, i.source_filename, i.uploaded_at, uploader.username AS uploaded_by,
                       i.result_json::text AS result_json
                FROM student_imports i
                JOIN users uploader ON uploader.id = i.uploaded_by
                WHERE (CAST(? AS text) IS NULL OR i.branch_scope = ?)
                ORDER BY i.uploaded_at DESC, i.id DESC
                """, (rs, row) -> new StudentImportView(
                rs.getObject("id", UUID.class), rs.getString("uploaded_by"),
                rs.getTimestamp("uploaded_at").toInstant().toString(), rs.getString("source_filename"),
                readResult(rs.getString("result_json"))), branchScope, branchScope);
    }

    private void saveStudent(int lineNumber, StudentData student, UUID importerId, MutableResult result) {
        List<StudentView> existing = lockedByRollNumber(student.rollNumber());
        if (existing.isEmpty()) {
            int inserted = jdbcTemplate.update("""
                    INSERT INTO students (id, roll_number, name, branch, year_of_study, section, regulation, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT (roll_number) DO NOTHING
                    """, UUID.randomUUID(), student.rollNumber(), student.name(), student.branch(),
                    student.yearOfStudy(), student.section(), student.regulation(), importerId);
            if (inserted == 1) {
                result.addedCount++;
                return;
            }
            existing = lockedByRollNumber(student.rollNumber());
            if (existing.isEmpty()) {
                result.reject(lineNumber, "This record changed during the import. Please retry.", student.rollNumber());
                return;
            }
        }

        StudentView old = existing.get(0);
        if (!old.branch().equals(student.branch())) {
            result.reject(lineNumber, "This roll number already belongs to a different branch.", student.rollNumber());
            return;
        }
        // An omitted or blank optional CSV field must not erase a saved value.
        student = new StudentData(student.rollNumber(), student.name() == null ? old.name() : student.name(),
                student.branch(), student.yearOfStudy() == null ? old.yearOfStudy() : student.yearOfStudy(),
                student.section() == null ? old.section() : student.section(),
                student.regulation() == null ? old.regulation() : student.regulation());
        StudentSnapshot oldValues = snapshot(old);
        StudentSnapshot newValues = snapshot(student);
        if (oldValues.equals(newValues)) {
            result.unchangedCount++;
            return;
        }
        jdbcTemplate.update("""
                UPDATE students SET name = ?, year_of_study = ?, section = ?, regulation = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, student.name(), student.yearOfStudy(), student.section(), student.regulation(), old.id());
        result.updatedCount++;
        result.updated.add(new UpdatedStudent(lineNumber, student.rollNumber(), oldValues, newValues));
    }

    private List<StudentView> lockedByRollNumber(String rollNumber) {
        return jdbcTemplate.query("""
                SELECT id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at
                FROM students WHERE roll_number = ? FOR UPDATE
                """, (rs, row) -> studentView(rs), rollNumber);
    }

    private StudentData parseStudent(
            CsvRow row,
            String rollNumber,
            int branchIndex,
            int yearIndex,
            int sectionIndex,
            int nameIndex,
            int regulationIndex,
            Map<String, String> branches,
            String branchScope) {
        if (rollNumber.length() > 120) throw new IllegalArgumentException("Roll number is longer than 120 characters.");
        String branchInput = valueAt(row, branchIndex).trim();
        if (branchInput.isEmpty()) throw new IllegalArgumentException("Branch is required.");
        String branch = branches.get(branchInput.toUpperCase(Locale.ROOT));
        if (branch == null) throw new IllegalArgumentException("Branch is not in config/reference-data.json.");
        if (branchScope != null && !branchScope.equalsIgnoreCase(branch)) {
            throw new IllegalArgumentException("Branch must match the signed-in controller's assigned branch.");
        }

        String yearInput = valueAt(row, yearIndex).trim();
        Integer year = yearInput.isEmpty() ? null : parseYear(yearInput);
        if (!yearInput.isEmpty() && year == null) {
            throw new IllegalArgumentException("Year must be 1 to 4, I to IV, or 1st to 4th (optionally with Year).");
        }
        String sectionInput = valueAt(row, sectionIndex).trim();
        String section = sectionInput.isEmpty() ? null : sectionInput.toUpperCase(Locale.ROOT);
        String nameInput = valueAt(row, nameIndex).trim();
        String name = nameInput.isEmpty() ? null : nameInput;
        if (section != null && section.length() > 80) throw new IllegalArgumentException("Section is longer than 80 characters.");
        if (name != null && name.length() > 200) throw new IllegalArgumentException("Name is longer than 200 characters.");
        String regulation = normalizeRegulation(valueAt(row, regulationIndex));
        return new StudentData(rollNumber, name, branch, year, section, regulation);
    }

    private ColumnMapping loadColumnMapping() {
        try (var input = Files.newInputStream(columnsFile)) {
            JsonNode root = objectMapper.readTree(input);
            ColumnMapping mapping = new ColumnMapping(
                    configuredHeader(root, "roll_number"), configuredHeader(root, "branch"),
                    configuredHeader(root, "year"), configuredHeader(root, "section"),
                    configuredHeader(root, "name"), configuredHeader(root, "regulation"));
            if (mapping.rollNumber() == null || mapping.branch() == null) {
                throw new IllegalArgumentException("Required roll_number and branch mappings are missing.");
            }
            return mapping;
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read " + columnsFile + ". Check its column-heading mappings.", exception);
        }
    }

    Map<String, String> configuredBranches() {
        try (var input = Files.newInputStream(referenceDataFile)) {
            JsonNode root = objectMapper.readTree(input);
            JsonNode branchValues = root.get("branches");
            if (branchValues == null || !branchValues.isArray()) throw new IllegalArgumentException("No branches are configured.");
            Map<String, String> branches = new HashMap<>();
            for (JsonNode branchValue : branchValues) {
                String branch = branchValue.asString("").trim();
                if (!branch.isEmpty()) branches.put(branch.toUpperCase(Locale.ROOT), branch);
            }
            if (branches.isEmpty()) throw new IllegalArgumentException("No branches are configured.");
            return branches;
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read branch choices from " + referenceDataFile + ".", exception);
        }
    }

    private StudentImportView findImport(UUID importId, String branchScope) {
        return jdbcTemplate.queryForObject("""
                SELECT i.id, i.source_filename, i.uploaded_at, uploader.username AS uploaded_by,
                       i.result_json::text AS result_json
                FROM student_imports i JOIN users uploader ON uploader.id = i.uploaded_by
                WHERE i.id = ? AND (CAST(? AS text) IS NULL OR i.branch_scope = ?)
                """, (rs, row) -> new StudentImportView(
                rs.getObject("id", UUID.class), rs.getString("uploaded_by"),
                rs.getTimestamp("uploaded_at").toInstant().toString(), rs.getString("source_filename"),
                readResult(rs.getString("result_json"))), importId, branchScope, branchScope);
    }

    private StudentImportResult readResult(String json) {
        try {
            return objectMapper.readValue(json, StudentImportResult.class);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not read a saved student import summary.", exception);
        }
    }

    private List<StudentView> queryStudents(String sql) {
        return jdbcTemplate.query(sql, (rs, row) -> studentView(rs));
    }

    static StudentView studentView(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new StudentView(rs.getObject("id", UUID.class), rs.getString("roll_number"),
                rs.getString("name"), rs.getString("branch"), rs.getObject("year_of_study", Integer.class),
                rs.getString("section"), rs.getString("regulation"), rs.getTimestamp("created_at").toInstant().toString(),
                rs.getTimestamp("updated_at").toInstant().toString());
    }

    UUID userId(String username) {
        List<UUID> ids = jdbcTemplate.query("SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The signed-in account is not enabled.");
        return ids.get(0);
    }

    private static String configuredHeader(JsonNode root, String name) {
        JsonNode value = root == null ? null : root.get(name);
        if (value == null || value.isNull()) return null;
        String text = value.asString("").trim();
        return text.isEmpty() ? null : text;
    }

    private static int findColumn(String configured, String field, Map<String, Integer> headers,
                                  boolean required, String... aliases) {
        Set<Integer> matches = new HashSet<>();
        if (configured != null && headers.containsKey(headerKey(configured))) {
            matches.add(headers.get(headerKey(configured)));
        }
        List<String> names = new ArrayList<>(List.of(aliases));
        names.add(field);
        for (String name : names) {
            Integer index = headers.get(headerKey(name));
            if (index != null) matches.add(index);
        }
        if (matches.size() > 1) throw badRequest("More than one CSV column matches " + field + ".");
        if (matches.isEmpty() && required) throw badRequest("The CSV is missing the " + field + " column.");
        return matches.isEmpty() ? -1 : matches.iterator().next();
    }

    private static void requireDistinctIndexes(int... indexes) {
        Set<Integer> used = new HashSet<>();
        for (int index : indexes) {
            if (index >= 0 && !used.add(index)) throw badRequest("Each student field must map to a different CSV column.");
        }
    }

    private static List<String> cleanHeaders(List<String> headers) {
        List<String> clean = new ArrayList<>(headers.size());
        for (int i = 0; i < headers.size(); i++) {
            String header = headers.get(i).trim();
            if (i == 0 && header.startsWith("\uFEFF")) header = header.substring(1);
            clean.add(header);
        }
        return clean;
    }

    private static Map<String, Integer> headerIndexes(List<String> headers) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String key = headerKey(headers.get(i));
            if (key.isEmpty()) continue;
            if (indexes.putIfAbsent(key, i) != null) {
                throw badRequest("The CSV contains a duplicate column heading: " + headers.get(i) + ".");
            }
        }
        return indexes;
    }

    private static String headerKey(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]+", "");
    }

    static String normalizeRegulation(String value) {
        String regulation = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (regulation.isEmpty()) return null;
        if (!regulation.matches("R[0-9]{2}")) {
            throw new IllegalArgumentException("Regulation must have the form R23 or R26.");
        }
        return regulation;
    }

    private static Map<String, Integer> rollNumberCounts(List<CsvRow> rows, int rollIndex) {
        Map<String, Integer> counts = new HashMap<>();
        for (CsvRow row : rows) {
            if (isBlankRow(row.values())) continue;
            String rollNumber = normalizeRollNumber(valueAt(row, rollIndex));
            if (!rollNumber.isEmpty()) counts.merge(rollNumber, 1, Integer::sum);
        }
        return counts;
    }

    private static boolean isBlankRow(List<String> values) {
        return values.stream().allMatch(value -> value == null || value.isBlank());
    }

    private static String valueAt(CsvRow row, int index) {
        return index < 0 || index >= row.values().size() ? "" : row.values().get(index);
    }

    static String normalizeRollNumber(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
    }

    private static Integer parseYear(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT)
                .replaceFirst("^YEAR\\s*", "")
                .replaceFirst("\\s*YEAR$", "")
                .trim();
        return switch (normalized) {
            case "1", "I", "1ST" -> 1;
            case "2", "II", "2ND" -> 2;
            case "3", "III", "3RD" -> 3;
            case "4", "IV", "4TH" -> 4;
            default -> null;
        };
    }

    private static StudentSnapshot snapshot(StudentView student) {
        return new StudentSnapshot(student.rollNumber(), student.name(), student.branch(), student.yearOfStudy(), student.section(), student.regulation());
    }

    private static StudentSnapshot snapshot(StudentData student) {
        return new StudentSnapshot(student.rollNumber(), student.name(), student.branch(), student.yearOfStudy(), student.section(), student.regulation());
    }

    private static String displayFilename(String originalFilename) {
        String name = originalFilename == null ? "student-list.csv" : originalFilename.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.trim();
        if (name.isEmpty()) name = "student-list.csv";
        return name.length() <= 255 ? name : name.substring(name.length() - 255);
    }

    private static String decodeUtf8(MultipartFile file) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(file.getBytes())).toString();
        } catch (CharacterCodingException exception) {
            throw badRequest("The CSV must be saved as UTF-8.");
        } catch (IOException exception) {
            throw badRequest("Could not read the uploaded CSV file.");
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record ColumnMapping(String rollNumber, String branch, String year, String section, String name, String regulation) {}

    private record StudentData(String rollNumber, String name, String branch, Integer yearOfStudy, String section, String regulation) {}

    private static class MutableResult {
        int addedCount;
        int updatedCount;
        int unchangedCount;
        int rejectedCount;
        final List<RejectedRow> rejected = new ArrayList<>();
        final List<UpdatedStudent> updated = new ArrayList<>();

        void reject(int line, String reason, String rollNumber) {
            rejectedCount++;
            rejected.add(new RejectedRow(line, rollNumber, reason));
        }

        StudentImportResult toResult() {
            return new StudentImportResult(addedCount, updatedCount, unchangedCount, rejectedCount,
                    List.copyOf(updated), List.copyOf(rejected));
        }
    }

    public record StudentView(
            UUID id, String rollNumber, String name, String branch, Integer yearOfStudy, String section, String regulation,
            String createdAt, String updatedAt) {}

    public record StudentSnapshot(String rollNumber, String name, String branch, Integer yearOfStudy, String section, String regulation) {}

    public record UpdatedStudent(int lineNumber, String rollNumber, StudentSnapshot oldValues, StudentSnapshot newValues) {}

    public record RejectedRow(int lineNumber, String rollNumber, String reason) {}

    public record StudentImportResult(
            int addedCount, int updatedCount, int unchangedCount, int rejectedCount,
            List<UpdatedStudent> updated, List<RejectedRow> rejected) {}

    public record StudentImportView(
            UUID id, String uploadedBy, String uploadedAt, String sourceFilename, StudentImportResult result) {}

    public record StudentListView(long totalCount, List<StudentView> students) {}
}

package com.answerscripts.exam;

import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.exception.DuplicateResourceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamService {

    private static final String DUPLICATE_EXAM_MESSAGE =
            "An exam already exists for this subject and academic year.";

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Path referenceDataFile;
    private final SubjectCatalogService subjectCatalogService;
    private final ChoiceRuleService choiceRuleService;
    private final BranchScopeService branchScopeService;

    public ExamService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            SubjectCatalogService subjectCatalogService,
            ChoiceRuleService choiceRuleService,
            BranchScopeService branchScopeService,
            @Value("${app.exam.reference-data-file:./config/reference-data.json}") String referenceDataFile) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.subjectCatalogService = subjectCatalogService;
        this.choiceRuleService = choiceRuleService;
        this.branchScopeService = branchScopeService;
        this.referenceDataFile = Path.of(referenceDataFile);
    }

    public ReferenceData referenceData() {
        try (var input = Files.newInputStream(referenceDataFile)) {
            ReferenceData data = objectMapper.readValue(input, ReferenceData.class);
            if (data == null || data.branches() == null || data.branches().isEmpty()
                    || data.years() == null || data.years().isEmpty()
                    || data.semesters() == null || data.semesters().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Exam reference data must include branches, years, and semesters.");
            }
            return data;
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read exam reference data.", exception);
        }
    }

    public ReferenceData referenceData(String username) {
        ReferenceData data = referenceData();
        String branch = branchScopeService.branchForController(username);
        return branch == null ? data : new ReferenceData(List.of(branch), data.years(), data.semesters());
    }

    public ControllerScope controllerScope(String username) {
        String branch = branchScopeService.branchForController(username);
        return new ControllerScope(branch != null, branch);
    }

    public List<SubjectCatalogService.SubjectOffering> subjectOfferings(
            Regulation regulation, String branch, Integer year, Integer semester) {
        return subjectCatalogService.options(regulation, branch, year, semester);
    }

    public List<SubjectCatalogService.SubjectOffering> subjectOfferings(
            String username, Regulation regulation, String branch, Integer year, Integer semester) {
        String assignedBranch = branchScopeService.branchForController(username);
        if (assignedBranch != null && branch != null) {
            branchScopeService.requireBranch(username, branch);
        }
        return subjectCatalogService.options(regulation, assignedBranch == null ? branch : assignedBranch, year, semester);
    }

    public List<ExamView> listExams() {
        return listExams(null, null);
    }

    public List<ExamView> listExams(String username, Integer year) {
        String branch = username == null ? null : branchScopeService.branchForController(username);
        List<ExamView> exams = jdbcTemplate.query("""
                SELECT e.id, e.name, e.exam_type, e.regulation, e.subject_name, e.subject_mapping_id, e.course_code, e.branch,
                       e.year, e.semester, e.exam_date, e.status,
                       creator.username AS created_by_username, e.created_at
                FROM exams e JOIN users creator ON creator.id = e.created_by
                WHERE (CAST(? AS text) IS NULL OR e.branch = ?)
                  AND (CAST(? AS integer) IS NULL OR e.year = ?)
                ORDER BY e.exam_date DESC, e.name, e.branch, e.year, e.semester, e.created_at DESC
                """, (rs, row) -> new ExamView(
                rs.getObject("id", UUID.class), rs.getString("name"), ExamType.valueOf(rs.getString("exam_type")),
                Regulation.valueOf(rs.getString("regulation")), rs.getString("subject_name"),
                rs.getString("subject_mapping_id"), rs.getString("course_code"), rs.getString("branch"),
                rs.getInt("year"), nullableInt(rs, "semester"), rs.getDate("exam_date").toLocalDate().toString(),
                rs.getString("status"), rs.getString("created_by_username"),
                rs.getTimestamp("created_at").toInstant().toString(), null), branch, branch, year, year);
        Map<UUID, ChoiceRuleService.ExamMarkingStructure> structures = choiceRuleService.listExamStructures()
                .stream().collect(java.util.stream.Collectors.toMap(
                        ChoiceRuleService.ExamMarkingStructure::examId, structure -> structure));
        return exams.stream().map(exam -> exam.withMarkingStructure(structures.get(exam.id()))).toList();
    }

    public List<OpenExamView> listOpenExams() {
        return jdbcTemplate.query("""
                SELECT e.id, e.name, e.exam_type, e.regulation, e.subject_name, e.course_code, e.branch, e.year, e.semester,
                       e.exam_date, paper.display_filename AS paper_name
                FROM exams e
                JOIN question_papers paper ON paper.exam_id = e.id AND paper.replaced = FALSE
                WHERE e.status = 'OPEN'
                ORDER BY e.exam_date DESC, e.name, e.subject_name, e.branch, e.year, e.semester
                """, (rs, row) -> new OpenExamView(rs.getObject("id", UUID.class), rs.getString("name"),
                ExamType.valueOf(rs.getString("exam_type")), Regulation.valueOf(rs.getString("regulation")),
                rs.getString("subject_name"), rs.getString("course_code"), rs.getString("branch"),
                rs.getInt("year"), nullableInt(rs, "semester"), rs.getDate("exam_date").toLocalDate().toString(),
                rs.getString("paper_name")));
    }

    @Transactional
    public UUID requireOpenExamPaper(UUID examId) {
        List<UUID> papers = jdbcTemplate.query("""
                SELECT paper.id
                FROM exams e
                JOIN question_papers paper ON paper.exam_id = e.id AND paper.replaced = FALSE
                WHERE e.id = ? AND e.status = 'OPEN'
                ORDER BY paper.uploaded_at DESC, paper.id DESC
                LIMIT 1 FOR SHARE OF e
                """, (rs, row) -> rs.getObject("id", UUID.class), examId);
        if (papers.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This exam is closed or has no current question paper.");
        }
        return papers.get(0);
    }

    public UUID enabledUserId(String username) {
        return userId(username);
    }

    public boolean exists(UUID examId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM exams WHERE id = ?)", Boolean.class, examId));
    }

    public void requireExamAccess(String username, UUID examId) {
        branchScopeService.requireExamAccess(username, examId);
    }

    public String examName(UUID examId) {
        List<String> names = jdbcTemplate.query(
                "SELECT name FROM exams WHERE id = ?", (rs, row) -> rs.getString("name"), examId);
        if (names.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        return names.get(0);
    }

    @Transactional
    public ExamView create(String username, ExamRequest request) {
        String branchScope = branchScopeService.branchForController(username);
        ExamFields fields = validate(request, null, branchScope, null);
        requireUniqueExam(fields, null);
        UUID creatorId = userId(username);
        UUID id = UUID.randomUUID();
        try {
            jdbcTemplate.update("""
                    INSERT INTO exams (id, name, exam_type, regulation, subject_name, subject_mapping_id, course_code,
                                       branch, year, semester, academic_year, exam_date, status, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, fields.name(), fields.examType().name(), fields.regulation().name(),
                    fields.subjectName(), fields.subjectMappingId(), fields.courseCode(),
                    fields.branch(), fields.year(), fields.semester(), fields.academicYear(),
                    Date.valueOf(fields.examDate()), fields.status(), creatorId);
        } catch (DuplicateKeyException exception) {
            throw duplicateExam(exception);
        }
        return find(id);
    }

    @Transactional
    public ExamView update(String username, UUID id, ExamRequest request) {
        branchScopeService.requireExamAccess(username, id);
        ExamView existing = find(id);
        String existingAcademicYear = academicYearFor(id);
        String branchScope = branchScopeService.branchForController(username);
        ExamFields fields;
        if (request.subjectMappingId() == null || request.subjectMappingId().isBlank()) {
            if (existing.subjectMappingId() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Choose a catalog subject mapping before saving this exam.");
            }
            fields = validateLegacyUpdate(request, existing, branchScope, existingAcademicYear);
        } else {
            fields = validate(request, existing, branchScope, existingAcademicYear);
        }
        requireUniqueExam(fields, id);
        try {
            jdbcTemplate.update("""
                    UPDATE exams SET name = ?, exam_type = ?, regulation = ?, subject_name = ?,
                                     subject_mapping_id = ?, course_code = ?, branch = ?, year = ?,
                                     semester = ?, academic_year = ?, exam_date = ?, status = ?
                    WHERE id = ?
                    """, fields.name(), fields.examType().name(), fields.regulation().name(),
                    fields.subjectName(), fields.subjectMappingId(), fields.courseCode(),
                    fields.branch(), fields.year(), fields.semester(), fields.academicYear(),
                    Date.valueOf(fields.examDate()), fields.status(), id);
        } catch (DuplicateKeyException exception) {
            throw duplicateExam(exception);
        }
        return find(id);
    }

    private ExamView find(UUID id) {
        List<ExamView> found = jdbcTemplate.query("""
                SELECT e.id, e.name, e.exam_type, e.regulation, e.subject_name, e.subject_mapping_id, e.course_code, e.branch,
                       e.year, e.semester, e.exam_date, e.status,
                       creator.username AS created_by_username, e.created_at
                FROM exams e JOIN users creator ON creator.id = e.created_by WHERE e.id = ?
                """, (rs, row) -> new ExamView(
                rs.getObject("id", UUID.class), rs.getString("name"), ExamType.valueOf(rs.getString("exam_type")),
                Regulation.valueOf(rs.getString("regulation")), rs.getString("subject_name"),
                rs.getString("subject_mapping_id"), rs.getString("course_code"), rs.getString("branch"),
                rs.getInt("year"), nullableInt(rs, "semester"), rs.getDate("exam_date").toLocalDate().toString(),
                rs.getString("status"), rs.getString("created_by_username"),
                rs.getTimestamp("created_at").toInstant().toString(), null), id);
        if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        return found.getFirst().withMarkingStructure(choiceRuleService.examStructure(id));
    }

    private ExamFields validate(
            ExamRequest request, ExamView existing, String branchScope, String existingAcademicYear) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exam details are required.");
        ExamType examType = request.examType();
        if (examType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an examination type.");
        }
        if (examType == ExamType.LEGACY && (existing == null || existing.examType() != ExamType.LEGACY)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose one of the available examination types.");
        }
        Regulation regulation = request.regulation() == null && existing != null
                ? existing.regulation() : request.regulation();
        if (regulation == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a regulation.");
        }
        String requestedBranch = required(request.branch(), "Branch", 80);
        if (branchScope != null && !branchScope.equalsIgnoreCase(requestedBranch)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This account can manage only its assigned branch.");
        }
        String branch = branchScope == null ? requestedBranch : branchScope;
        ReferenceData references = referenceData();
        if (!references.branches().contains(branch)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a branch from the reference list.");
        }
        if (request.year() == null || !references.years().contains(request.year())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a year from the reference list.");
        }
        if (request.semester() == null || !references.semesters().contains(request.semester())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a semester from the reference list.");
        }
        SubjectCatalogService.SubjectOffering offering = subjectCatalogService.require(
                request.subjectMappingId(), regulation, branch, request.year(), request.semester());
        String name = examType == ExamType.LEGACY ? existing.name() : examType.displayName();
        String examDate = requiredDate(request.examDate());
        return new ExamFields(name, examType, regulation, offering.subjectName(), offering.id(), offering.courseCode(),
                branch, request.year(), request.semester(), examDate, validStatus(request.status()),
                validAcademicYear(request.academicYear(),
                        existingAcademicYear == null ? academicYearForDate(examDate) : existingAcademicYear));
    }

    private ExamFields validateLegacyUpdate(
            ExamRequest request, ExamView existing, String branchScope, String existingAcademicYear) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exam details are required.");
        ExamType examType = request.examType() == null ? existing.examType() : request.examType();
        if (examType == ExamType.LEGACY) {
            examType = existing.examType();
        }
        String name = examType == ExamType.LEGACY ? existing.name() : examType.displayName();
        Regulation regulation = request.regulation() == null ? existing.regulation() : request.regulation();
        if (branchScope != null && !branchScope.equalsIgnoreCase(existing.branch())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This account can manage only its assigned branch.");
        }
        String examDate = requiredDate(request.examDate());
        return new ExamFields(name, examType, regulation, existing.subjectName(), null,
                existing.courseCode(), existing.branch(), existing.year(), existing.semester(),
                examDate, validStatus(request.status()),
                validAcademicYear(request.academicYear(), existingAcademicYear));
    }

    private void requireUniqueExam(ExamFields fields, UUID currentId) {
        if (fields.subjectMappingId() == null || fields.semester() == null) return;

        String sql = """
                SELECT EXISTS (
                    SELECT 1 FROM exams
                    WHERE name = ? AND branch = ? AND regulation = ? AND year = ? AND semester = ?
                      AND academic_year = ? AND subject_mapping_id = ?
                """;
        Object[] parameters = {
            fields.name(), fields.branch(), fields.regulation().name(), fields.year(), fields.semester(),
            fields.academicYear(), fields.subjectMappingId()
        };
        if (currentId != null) {
            sql += " AND id <> ?";
            parameters = java.util.Arrays.copyOf(parameters, parameters.length + 1);
            parameters[parameters.length - 1] = currentId;
        }
        sql += ")";

        if (Boolean.TRUE.equals(jdbcTemplate.queryForObject(sql, Boolean.class, parameters))) {
            throw new DuplicateResourceException(DUPLICATE_EXAM_MESSAGE);
        }
    }

    private String academicYearFor(UUID id) {
        return jdbcTemplate.queryForObject(
                "SELECT academic_year FROM exams WHERE id = ?", String.class, id);
    }

    private static String academicYearForDate(String examDate) {
        int startYear = LocalDate.parse(examDate).getYear();
        return String.format(java.util.Locale.ROOT, "%04d-%04d", startYear, startYear + 1);
    }

    private String validAcademicYear(String requested, String fallback) {
        String value = requested == null || requested.isBlank() ? fallback : requested.trim();
        if (value == null || !value.matches("[0-9]{4}-[0-9]{4}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Academic year must use the YYYY-YYYY format, for example 2026-2027.");
        }
        int startYear = Integer.parseInt(value.substring(0, 4));
        int endYear = Integer.parseInt(value.substring(5));
        if (endYear != startYear + 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Academic year must contain two consecutive years, for example 2026-2027.");
        }
        return value;
    }

    private static DuplicateResourceException duplicateExam(DuplicateKeyException cause) {
        return new DuplicateResourceException(DUPLICATE_EXAM_MESSAGE, cause);
    }

    private String requiredDate(String date) {
        String clean = required(date, "Exam date", 10);
        try {
            java.time.LocalDate.parse(clean);
            return clean;
        } catch (java.time.DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid exam date.");
        }
    }

    private String validStatus(String requestedStatus) {
        String status = requestedStatus == null ? "OPEN" : requestedStatus.trim().toUpperCase(java.util.Locale.ROOT);
        if (!status.equals("OPEN") && !status.equals("CLOSED")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be OPEN or CLOSED.");
        }
        return status;
    }

    private UUID userId(String username) {
        List<UUID> ids = jdbcTemplate.query(
                "SELECT id FROM users WHERE username = ? AND enabled = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The signed-in account is not enabled.");
        return ids.get(0);
    }

    private static Integer nullableInt(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private String required(String value, String label, int max) {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty() || clean.length() > max) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    label + " is required and must be at most " + max + " characters.");
        }
        return clean;
    }

    public record ReferenceData(List<String> branches, List<Integer> years, List<Integer> semesters) {}

    public record ControllerScope(boolean branchScoped, String branch) {}

    public record OpenExamView(UUID id, String name, ExamType examType, Regulation regulation,
                               String subjectName, String courseCode,
                               String branch, int year, Integer semester, String examDate,
                               String questionPaperName) {}

    public record ExamRequest(ExamType examType, Regulation regulation, String subjectName,
                              String subjectMappingId, String courseCode, String branch,
                              Integer year, Integer semester, String examDate, String status,
                              String academicYear) {}

    public record ExamView(UUID id, String name, ExamType examType, Regulation regulation,
                           String subjectName, String subjectMappingId, String courseCode,
                           String branch, int year, Integer semester, String examDate, String status,
                           String createdByUsername, String createdAt,
                           ChoiceRuleService.ExamMarkingStructure markingStructure) {
        public ExamView withMarkingStructure(ChoiceRuleService.ExamMarkingStructure structure) {
            return new ExamView(id, name, examType, regulation, subjectName, subjectMappingId, courseCode, branch, year,
                    semester, examDate, status, createdByUsername, createdAt, structure);
        }
    }

    private record ExamFields(String name, ExamType examType, Regulation regulation,
                              String subjectName, String subjectMappingId, String courseCode,
                              String branch, int year, Integer semester, String examDate, String status,
                              String academicYear) {}
}

package com.answerscripts.exam;

import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Path referenceDataFile;
    private final SubjectCatalogService subjectCatalogService;

    public ExamService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            SubjectCatalogService subjectCatalogService,
            @Value("${app.exam.reference-data-file:./config/reference-data.json}") String referenceDataFile) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.subjectCatalogService = subjectCatalogService;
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

    public List<SubjectCatalogService.SubjectOffering> subjectOfferings(
            String branch, Integer year, Integer semester) {
        return subjectCatalogService.options(branch, year, semester);
    }

    public List<ExamView> listExams() {
        return jdbcTemplate.query("""
                SELECT e.id, e.name, e.subject_name, e.subject_mapping_id, e.course_code, e.branch,
                       e.year, e.semester, e.exam_date, e.status,
                       creator.username AS created_by_username, e.created_at
                FROM exams e JOIN users creator ON creator.id = e.created_by
                ORDER BY e.exam_date DESC, e.name, e.branch, e.year, e.semester, e.created_at DESC
                """, (rs, row) -> new ExamView(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("subject_name"),
                rs.getString("subject_mapping_id"), rs.getString("course_code"), rs.getString("branch"),
                rs.getInt("year"), nullableInt(rs, "semester"), rs.getDate("exam_date").toLocalDate().toString(),
                rs.getString("status"), rs.getString("created_by_username"),
                rs.getTimestamp("created_at").toInstant().toString()));
    }

    public List<OpenExamView> listOpenExams() {
        return jdbcTemplate.query("""
                SELECT e.id, e.name, e.subject_name, e.course_code, e.branch, e.year, e.semester,
                       e.exam_date, paper.display_filename AS paper_name
                FROM exams e
                JOIN question_papers paper ON paper.exam_id = e.id AND paper.replaced = FALSE
                WHERE e.status = 'OPEN'
                ORDER BY e.exam_date DESC, e.name, e.subject_name, e.branch, e.year, e.semester
                """, (rs, row) -> new OpenExamView(rs.getObject("id", UUID.class), rs.getString("name"),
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

    public String examName(UUID examId) {
        List<String> names = jdbcTemplate.query(
                "SELECT name FROM exams WHERE id = ?", (rs, row) -> rs.getString("name"), examId);
        if (names.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        return names.get(0);
    }

    @Transactional
    public ExamView create(String username, ExamRequest request) {
        ExamFields fields = validate(request);
        UUID creatorId = userId(username);
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO exams (id, name, subject_name, subject_mapping_id, course_code, branch, year,
                                   semester, exam_date, status, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, fields.name(), fields.subjectName(), fields.subjectMappingId(), fields.courseCode(),
                fields.branch(), fields.year(), fields.semester(), Date.valueOf(fields.examDate()),
                fields.status(), creatorId);
        return find(id);
    }

    @Transactional
    public ExamView update(UUID id, ExamRequest request) {
        ExamView existing = find(id);
        ExamFields fields;
        if (request.subjectMappingId() == null || request.subjectMappingId().isBlank()) {
            if (existing.subjectMappingId() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Choose a catalog subject mapping before saving this exam.");
            }
            fields = validateLegacyUpdate(request, existing);
        } else {
            fields = validate(request);
        }
        jdbcTemplate.update("""
                UPDATE exams SET name = ?, subject_name = ?, subject_mapping_id = ?, course_code = ?,
                                 branch = ?, year = ?, semester = ?, exam_date = ?, status = ?
                WHERE id = ?
                """, fields.name(), fields.subjectName(), fields.subjectMappingId(), fields.courseCode(),
                fields.branch(), fields.year(), fields.semester(), Date.valueOf(fields.examDate()),
                fields.status(), id);
        return find(id);
    }

    private ExamView find(UUID id) {
        List<ExamView> found = jdbcTemplate.query("""
                SELECT e.id, e.name, e.subject_name, e.subject_mapping_id, e.course_code, e.branch,
                       e.year, e.semester, e.exam_date, e.status,
                       creator.username AS created_by_username, e.created_at
                FROM exams e JOIN users creator ON creator.id = e.created_by WHERE e.id = ?
                """, (rs, row) -> new ExamView(
                rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("subject_name"),
                rs.getString("subject_mapping_id"), rs.getString("course_code"), rs.getString("branch"),
                rs.getInt("year"), nullableInt(rs, "semester"), rs.getDate("exam_date").toLocalDate().toString(),
                rs.getString("status"), rs.getString("created_by_username"),
                rs.getTimestamp("created_at").toInstant().toString()), id);
        if (found.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        return found.get(0);
    }

    private ExamFields validate(ExamRequest request) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exam details are required.");
        String name = required(request.name(), "Exam name", 200);
        String branch = required(request.branch(), "Branch", 80);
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
                request.subjectMappingId(), branch, request.year(), request.semester());
        return new ExamFields(name, offering.subjectName(), offering.id(), offering.courseCode(),
                branch, request.year(), request.semester(), requiredDate(request.examDate()),
                validStatus(request.status()));
    }

    private ExamFields validateLegacyUpdate(ExamRequest request, ExamView existing) {
        if (request == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Exam details are required.");
        return new ExamFields(required(request.name(), "Exam name", 200), existing.subjectName(), null,
                existing.courseCode(), existing.branch(), existing.year(), existing.semester(),
                requiredDate(request.examDate()), validStatus(request.status()));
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

    public record OpenExamView(UUID id, String name, String subjectName, String courseCode,
                               String branch, int year, Integer semester, String examDate,
                               String questionPaperName) {}

    public record ExamRequest(String name, String subjectName, String subjectMappingId, String courseCode,
                              String branch, Integer year, Integer semester, String examDate, String status) {}

    public record ExamView(UUID id, String name, String subjectName, String subjectMappingId, String courseCode,
                           String branch, int year, Integer semester, String examDate, String status,
                           String createdByUsername, String createdAt) {}

    private record ExamFields(String name, String subjectName, String subjectMappingId, String courseCode,
                              String branch, int year, Integer semester, String examDate, String status) {}
}

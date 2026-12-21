package com.answerscripts.student;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.student.StudentService.StudentView;
import tools.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentRosterService {
    private static final String COLUMNS = "id, roll_number, name, branch, year_of_study, section, regulation, created_at, updated_at";
    private static final int PAGE_SIZE = 25;
    private final JdbcTemplate jdbc;
    private final StudentService students;
    private final BranchScopeService branchScope;
    private final ObjectMapper mapper;

    public StudentRosterService(JdbcTemplate jdbc, StudentService students, BranchScopeService branchScope, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.students = students;
        this.branchScope = branchScope;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public RosterDirectory groups(String username) {
        String scope = branchScope.branchForController(username);
        String filter = scope == null ? "" : " WHERE branch = ?";
        Object[] args = scope == null ? new Object[0] : new Object[] { scope };
        List<RosterGroup> groups = jdbc.query("SELECT branch, year_of_study, regulation, COUNT(*) AS count FROM students" + filter
                        + " GROUP BY branch, year_of_study, regulation ORDER BY branch, year_of_study NULLS LAST, regulation NULLS LAST",
                (rs, row) -> new RosterGroup(rs.getString("branch"), rs.getObject("year_of_study", Integer.class),
                        rs.getString("regulation"), rs.getLong("count")), args);
        TreeSet<String> available = new TreeSet<>();
        if (scope == null) {
            available.addAll(students.configuredBranches().values());
            groups.forEach(group -> available.add(group.branch()));
        } else {
            available.add(scope);
        }
        List<String> branches = List.copyOf(available);
        return new RosterDirectory(branches, groups);
    }

    @Transactional(readOnly = true)
    public RosterPage page(String username, String branch, Integer year, String regulation, String search, int page) {
        if (page < 0 || page > 1_000_000) throw problem(HttpStatus.BAD_REQUEST, "Invalid page number.");
        if (year != null && (year < 0 || year > 4)) throw problem(HttpStatus.BAD_REQUEST, "Invalid academic year.");
        String scope = branchScope.branchForController(username);
        String selected = branch == null || branch.isBlank() ? scope : canonicalBranch(branch);
        if (scope != null && !scope.equals(selected)) throw problem(HttpStatus.NOT_FOUND, "Branch not found.");
        List<String> conditions = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (selected != null) { conditions.add("branch = ?"); args.add(selected); }
        if (year != null) {
            if (year == 0) conditions.add("year_of_study IS NULL");
            else { conditions.add("year_of_study = ?"); args.add(year); }
        }
        if (regulation != null && !regulation.isBlank()) {
            if (regulation.equalsIgnoreCase("UNSPECIFIED")) conditions.add("regulation IS NULL");
            else {
                String value = regulation(regulation);
                conditions.add("regulation = ?"); args.add(value);
            }
        }
        String term = StudentService.normalizeRollNumber(search);
        if (!term.isEmpty()) { conditions.add("POSITION(? IN roll_number) > 0"); args.add(term); }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM students" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(PAGE_SIZE);
        pageArgs.add((long) page * PAGE_SIZE);
        List<StudentView> rows = jdbc.query("SELECT " + COLUMNS + " FROM students" + where
                        + " ORDER BY roll_number, id LIMIT ? OFFSET ?",
                (rs, row) -> StudentService.studentView(rs), pageArgs.toArray());
        return new RosterPage(total == null ? 0 : total, page, PAGE_SIZE, rows);
    }

    @Transactional
    public StudentView update(String username, UUID id, StudentUpdate request) {
        StudentView old = lockedStudent(username, id);
        if (!old.updatedAt().equals(request.updatedAt())) {
            throw problem(HttpStatus.CONFLICT, "This student changed since you opened the form. Reload and try again.");
        }
        String roll = StudentService.normalizeRollNumber(request.rollNumber());
        if (roll.isEmpty() || roll.length() > 120) throw problem(HttpStatus.BAD_REQUEST, "Enter a roll number up to 120 characters.");
        String branch = canonicalBranch(request.branch());
        String scope = branchScope.branchForController(username);
        if (scope != null && !scope.equals(branch)) throw problem(HttpStatus.BAD_REQUEST, "Branch must match the assigned branch.");
        if (request.yearOfStudy() != null && (request.yearOfStudy() < 1 || request.yearOfStudy() > 4)) {
            throw problem(HttpStatus.BAD_REQUEST, "Year must be between 1 and 4.");
        }
        String name = optionalText(request.name(), 200, "Name");
        String section = optionalText(request.section(), 80, "Section");
        if (section != null) section = section.toUpperCase(Locale.ROOT);
        String regulation = regulation(request.regulation());
        UUID actor = students.userId(username);
        try {
            jdbc.update("""
                    UPDATE students SET roll_number = ?, name = ?, branch = ?, year_of_study = ?, section = ?,
                        regulation = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?
                    """, roll, name, branch, request.yearOfStudy(), section, regulation, id);
        } catch (DuplicateKeyException exception) {
            throw problem(HttpStatus.CONFLICT, "Another student already has this roll number.");
        }
        StudentView updated = lockedStudent(username, id);
        recordChange(id, actor, ChangeOperation.UPDATE, old, updated);
        return updated;
    }

    @Transactional
    public void delete(String username, UUID id, String updatedAt) {
        StudentView old = lockedStudent(username, id);
        if (!old.updatedAt().equals(updatedAt)) {
            throw problem(HttpStatus.CONFLICT, "This student changed. Reload before deleting.");
        }
        Boolean linked = jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM answer_submissions WHERE student_id = ?)
                    OR EXISTS(SELECT 1 FROM student_link_changes WHERE old_student_id = ? OR new_student_id = ?)
                """, Boolean.class, id, id, id);
        if (Boolean.TRUE.equals(linked)) {
            throw problem(HttpStatus.CONFLICT, "This student is linked to submissions or correction history and cannot be deleted.");
        }
        UUID actor = students.userId(username);
        try {
            jdbc.update("DELETE FROM students WHERE id = ?", id);
        } catch (DataIntegrityViolationException exception) {
            throw problem(HttpStatus.CONFLICT, "This student is referenced by another record and cannot be deleted.");
        }
        recordChange(id, actor, ChangeOperation.DELETE, old, null);
    }

    private StudentView lockedStudent(String username, UUID id) {
        String scope = branchScope.branchForController(username);
        String filter = scope == null ? "" : " AND branch = ?";
        Object[] args = scope == null ? new Object[] { id } : new Object[] { id, scope };
        return jdbc.query("SELECT " + COLUMNS + " FROM students WHERE id = ?" + filter + " FOR UPDATE",
                (rs, row) -> StudentService.studentView(rs), args).stream().findFirst()
                .orElseThrow(() -> problem(HttpStatus.NOT_FOUND, "Student not found."));
    }

    private String canonicalBranch(String branch) {
        String value = branch == null ? "" : branch.trim().toUpperCase(Locale.ROOT);
        String result = students.configuredBranches().get(value);
        if (result == null) throw problem(HttpStatus.BAD_REQUEST, "Choose a configured branch.");
        return result;
    }

    private static String regulation(String value) {
        try { return StudentService.normalizeRegulation(value); }
        catch (IllegalArgumentException exception) { throw problem(HttpStatus.BAD_REQUEST, exception.getMessage()); }
    }

    private static String optionalText(String value, int max, String label) {
        String text = value == null ? "" : value.trim();
        if (text.length() > max) throw problem(HttpStatus.BAD_REQUEST, label + " is too long.");
        return text.isEmpty() ? null : text;
    }

    private void recordChange(UUID id, UUID actor, ChangeOperation operation, StudentView old, StudentView updated) {
        try {
            jdbc.update("""
                    INSERT INTO student_record_changes (id, student_id, changed_by, operation, old_values, new_values)
                    VALUES (?, ?, ?, ?, ?::jsonb, ?::jsonb)
                    """, UUID.randomUUID(), id, actor, operation.name(), mapper.writeValueAsString(old),
                    updated == null ? null : mapper.writeValueAsString(updated));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not save the student change history.", exception);
        }
    }

    private static ResponseStatusException problem(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    private enum ChangeOperation { UPDATE, DELETE }

    public record RosterGroup(String branch, Integer yearOfStudy, String regulation, long count) {}
    public record RosterDirectory(List<String> branches, List<RosterGroup> groups) {}
    public record RosterPage(long totalCount, int page, int pageSize, List<StudentView> students) {}
    public record StudentUpdate(String rollNumber, String name, String branch, Integer yearOfStudy,
                                String section, String regulation, String updatedAt) {}
}

package com.answerscripts.faculty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.user.UserRole;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class FacultyBranchScopePostgresTest {

    @Test
    void facultyImportCreatesOneTimePasswordAndBranchScopedProfile() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "branch_faculty_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            Flyway.configure().dataSource(url, username, password).schemas(schema).defaultSchema(schema)
                    .createSchemas(false).locations("classpath:db/migration").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(withSchema(url, schema), username, password));
            UUID cseController = addUser(jdbc, "cse-controller", UserRole.BRANCH_EXAM_CONTROLLER, "CSE");
            UUID eeeController = addUser(jdbc, "eee-controller", UserRole.BRANCH_EXAM_CONTROLLER, "EEE");
            UUID cseExam = addExam(jdbc, cseController, "CSE");
            UUID eeeExam = addExam(jdbc, eeeController, "EEE");

            BranchScopeService scope = new BranchScopeService(jdbc);
            scope.requireExamAccess("cse-controller", cseExam);
            ResponseStatusException denied = assertThrows(ResponseStatusException.class,
                    () -> scope.requireExamAccess("cse-controller", eeeExam));
            assertEquals(404, denied.getStatusCode().value());

            BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
            FacultyService facultyService = new FacultyService(jdbc, encoder, scope);
            MockMultipartFile csv = new MockMultipartFile("file", "faculty.csv", "text/csv",
                    ("username,display_name,department\n"
                            + "faculty.one,\"Faculty, One\",Mathematics\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            FacultyService.FacultyImportResult imported = facultyService.importCsv("cse-controller", csv);
            assertEquals("CSE", imported.branch());
            assertEquals(FacultyService.FacultyImportStatus.CREATED, imported.rows().getFirst().status());
            assertEquals(1, imported.temporaryCredentials().size());
            String temporaryPassword = imported.temporaryCredentials().getFirst().temporaryPassword();
            String passwordHash = jdbc.queryForObject(
                    "SELECT password_hash FROM users WHERE username = 'faculty.one'", String.class);
            assertTrue(encoder.matches(temporaryPassword, passwordHash));
            assertFalse(passwordHash.equals(temporaryPassword));
            assertTrue(jdbc.queryForObject(
                    "SELECT must_change_password FROM users WHERE username = 'faculty.one'", Boolean.class));
            assertEquals("Mathematics", jdbc.queryForObject("""
                    SELECT profile.primary_department FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty.one'
                    """, String.class));
            assertEquals("CSE", jdbc.queryForObject("""
                    SELECT branch FROM faculty_branches link JOIN users faculty ON faculty.id = link.faculty_user_id
                    WHERE faculty.username = 'faculty.one'
                    """, String.class));
            assertEquals(1, facultyService.list("cse-controller").size());
            assertTrue(facultyService.list("eee-controller").isEmpty());

            FacultyService.FacultyImportResult repeated = facultyService.importCsv("cse-controller", csv);
            assertTrue(repeated.temporaryCredentials().isEmpty());
            assertEquals(1, repeated.rows().size());
            assertEquals(FacultyService.FacultyImportStatus.UPDATED, repeated.rows().getFirst().status());
            assertTrue(encoder.matches(temporaryPassword, jdbc.queryForObject(
                    "SELECT password_hash FROM users WHERE username = 'faculty.one'", String.class)));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM faculty_branches", Integer.class));
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private static UUID addUser(JdbcTemplate jdbc, String username, UserRole role, String branch) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO users (id, username, display_name, password_hash, role, branch_scope, enabled)
                VALUES (?, ?, ?, 'hash', ?, ?, TRUE)
                """, id, username, username, role.name(), role == UserRole.BRANCH_EXAM_CONTROLLER ? branch : null);
        return id;
    }

    private static UUID addExam(JdbcTemplate jdbc, UUID createdBy, String branch) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exams (id, name, subject_name, branch, year, exam_date, status, created_by)
                VALUES (?, ?, 'Subject', ?, 1, CURRENT_DATE, 'OPEN', ?)
                """, id, branch + " exam", branch, createdBy);
        return id;
    }

    private static DriverManagerDataSource dataSource(String url, String username, String password) {
        DriverManagerDataSource source = new DriverManagerDataSource(url, username, password);
        source.setDriverClassName("org.postgresql.Driver");
        return source;
    }

    private static String withSchema(String url, String schema) {
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema;
    }
}

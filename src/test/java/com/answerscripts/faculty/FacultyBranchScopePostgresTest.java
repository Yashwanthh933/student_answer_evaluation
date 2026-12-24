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
            addUser(jdbc, "global-controller", UserRole.EXAM_CONTROLLER, null);
            addUser(jdbc, "super-admin", UserRole.SUPER_ADMIN, null);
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
                    ("name,email,designation\n"
                            + "\"Faculty, One\",ONE@example.com,Professor\n"
                            + "Faculty Two,one@example.com,Lecturer\n"
                            + "Faculty Three,three@example.com,Assistant\n")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            FacultyService.FacultyImportResult imported = facultyService.importCsv("cse-controller", csv);
            assertEquals("CSE", imported.branch());
            assertEquals(FacultyService.FacultyImportStatus.CREATED, imported.rows().getFirst().status());
            assertEquals(FacultyService.FacultyImportStatus.REJECTED, imported.rows().get(1).status());
            assertEquals(FacultyService.FacultyImportStatus.CREATED, imported.rows().get(2).status());
            assertEquals(2, imported.temporaryCredentials().size());
            String temporaryPassword = imported.temporaryCredentials().getFirst().temporaryPassword();
            String passwordHash = jdbc.queryForObject(
                    "SELECT password_hash FROM users WHERE username = 'faculty_one'", String.class);
            assertTrue(encoder.matches(temporaryPassword, passwordHash));
            assertFalse(passwordHash.equals(temporaryPassword));
            assertTrue(jdbc.queryForObject(
                    "SELECT must_change_password FROM users WHERE username = 'faculty_one'", Boolean.class));
            assertEquals("CSE", jdbc.queryForObject("""
                    SELECT profile.primary_department FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty_one'
                    """, String.class));
            assertEquals("one@example.com", jdbc.queryForObject("""
                    SELECT profile.email FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty_one'
                    """, String.class));
            assertEquals("Professor", jdbc.queryForObject("""
                    SELECT profile.designation FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty_one'
                    """, String.class));
            assertEquals("CSE", jdbc.queryForObject("""
                    SELECT branch FROM faculty_branches link JOIN users faculty ON faculty.id = link.faculty_user_id
                    WHERE faculty.username = 'faculty_one'
                    """, String.class));
            assertEquals(2, facultyService.list("cse-controller").size());
            assertTrue(facultyService.list("eee-controller").isEmpty());
            FacultyService.FacultyView view = facultyService.list("cse-controller").getFirst();
            assertEquals("CSE", view.branch());
            assertEquals(FacultyService.FacultyStatus.ACTIVE, view.status());

            ResponseStatusException examControllerDenied = assertThrows(ResponseStatusException.class,
                    () -> facultyService.importCsv("global-controller", csv));
            assertEquals(403, examControllerDenied.getStatusCode().value());
            ResponseStatusException superAdminDenied = assertThrows(ResponseStatusException.class,
                    () -> facultyService.importCsv("super-admin", csv));
            assertEquals(403, superAdminDenied.getStatusCode().value());

            FacultyService.FacultyImportResult repeated = facultyService.importCsv("cse-controller", csv);
            assertTrue(repeated.temporaryCredentials().isEmpty());
            assertEquals(3, repeated.rows().size());
            assertEquals(FacultyService.FacultyImportStatus.UPDATED, repeated.rows().getFirst().status());
            assertEquals(FacultyService.FacultyImportStatus.REJECTED, repeated.rows().get(1).status());
            assertEquals(FacultyService.FacultyImportStatus.UPDATED, repeated.rows().get(2).status());
            assertTrue(encoder.matches(temporaryPassword, jdbc.queryForObject(
                    "SELECT password_hash FROM users WHERE username = 'faculty.one'", String.class)));
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM faculty_branches", Integer.class));

            MockMultipartFile oldFormatCsv = new MockMultipartFile("file", "faculty.csv", "text/csv",
                    ("name,email\n"
                            + "\"Faculty, One\",one@example.com\n")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            facultyService.importCsv("cse-controller", oldFormatCsv);
            assertEquals("one@example.com", jdbc.queryForObject("""
                    SELECT profile.email FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty_one'
                    """, String.class));
            assertEquals("Professor", jdbc.queryForObject("""
                    SELECT profile.designation FROM faculty_profiles profile
                    JOIN users faculty ON faculty.id = profile.user_id WHERE faculty.username = 'faculty_one'
                    """, String.class));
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

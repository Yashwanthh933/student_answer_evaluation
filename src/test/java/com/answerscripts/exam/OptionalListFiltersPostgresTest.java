package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.student.StudentService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.ObjectMapper;

class OptionalListFiltersPostgresTest {

    @Test
    void optionalFiltersAndImportLookupsWorkWithPostgres() {
        String url = System.getenv().getOrDefault("PROCESSING_TEST_DB_URL", "jdbc:postgresql://localhost:5432/postgres");
        String username = System.getenv().getOrDefault("PROCESSING_TEST_DB_USERNAME", System.getProperty("user.name"));
        String password = System.getenv("PROCESSING_TEST_DB_PASSWORD");
        JdbcTemplate admin = new JdbcTemplate(dataSource(url, username, password));
        String schema = "optional_filters_test_" + UUID.randomUUID().toString().replace("-", "");
        admin.execute("CREATE SCHEMA " + schema);
        try {
            Flyway.configure().dataSource(url, username, password).schemas(schema).defaultSchema(schema)
                    .createSchemas(false).locations("classpath:db/migration").load().migrate();
            JdbcTemplate jdbc = new JdbcTemplate(dataSource(
                    url + (url.contains("?") ? "&" : "?") + "currentSchema=" + schema, username, password));
            UUID creator = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO users (id, username, password_hash, enabled, display_name, role)
                    VALUES (?, 'controller', 'unused-test-hash', TRUE, 'Controller', 'EXAM_CONTROLLER')
                    """, creator);
            jdbc.update("""
                    INSERT INTO exams (name, subject_name, branch, year, exam_date, created_by)
                    VALUES ('Mid Term 1', 'Math', 'CSE', 1, CURRENT_DATE, ?),
                           ('Mid Term 2', 'Physics', 'ECE', 2, CURRENT_DATE, ?)
                    """, creator, creator);

            BranchScopeService scope = mock(BranchScopeService.class);
            when(scope.branchForController("cse")).thenReturn("CSE");
            ChoiceRuleService choices = mock(ChoiceRuleService.class);
            when(choices.listExamStructures()).thenReturn(List.of());
            ObjectMapper mapper = new ObjectMapper();
            ExamService exams = new ExamService(jdbc, mapper, null, choices, scope, "config/reference-data.json");
            assertEquals(2, exams.listExams(null, null).size());
            assertEquals(1, exams.listExams("cse", null).size());
            assertEquals(1, exams.listExams(null, 2).size());
            assertEquals(0, exams.listExams("cse", 2).size());

            RubricService rubrics = new RubricService(jdbc, scope);
            assertEquals(2, rubrics.listExams("controller").size());
            assertEquals(1, rubrics.listExams("cse").size());

            StudentService students = new StudentService(jdbc, mapper, scope,
                    "config/student-list-columns.json", "config/reference-data.json");
            var csv = new MockMultipartFile("file", "students.csv", "text/csv",
                    "Roll Number,branch,year,section,Student Name\nR01,CSE,1,A,Example\n"
                            .getBytes(StandardCharsets.UTF_8));
            assertEquals(1, students.importCsv("controller", csv).result().addedCount());
            assertEquals(1, students.listImports("controller").size());
            assertEquals(0, students.listImports("cse").size());
        } finally {
            admin.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    private DriverManagerDataSource dataSource(String url, String username, String password) {
        DriverManagerDataSource source = new DriverManagerDataSource(url);
        source.setUsername(username);
        if (password != null) source.setPassword(password);
        return source;
    }
}

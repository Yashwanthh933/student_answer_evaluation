package com.answerscripts.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class LegacyWorkspaceRedirectControllerTest {

    private final LegacyWorkspaceRedirectController redirects = new LegacyWorkspaceRedirectController();

    @Test
    void mapsAcademicPagesAndKeepsTheirSelection() {
        assertEquals("/app/#/workspace/exams", redirects.destination("exams", Map.of()).toString());
        assertEquals("/app/#/workspace/question-papers?exam=exam-1",
                redirects.destination("question-paper", Map.of("exam", List.of("exam-1"))).toString());
        assertEquals("/app/#/workspace/students?branch=Data+Science&search=23A%2B1",
                redirects.destination("students", Map.of("branch", List.of("Data Science"),
                        "search", List.of("23A+1"))).toString());
        assertEquals("/app/#/workspace/roll-call?examId=exam-1&studentId=student-1&page=2",
                redirects.destination("roll-call", Map.of("examId", List.of("exam-1"),
                        "studentId", List.of("student-1"), "page", List.of("2"))).toString());
    }

    @Test
    void opensSubmissionDetailsOrTheListWhenTheLinkHasNoValidId() {
        String id = "123e4567-e89b-12d3-a456-426614174000";
        assertEquals("/app/#/workspace/new-submission/" + id,
                redirects.destination("confirm-student", Map.of("submissionId", List.of(id))).toString());
        assertEquals("/app/#/workspace/my-reviews/" + id,
                redirects.destination("my-review", Map.of("submissionId", List.of(id))).toString());
        assertEquals("/app/#/workspace/my-reviews",
                redirects.destination("my-review", Map.of("submissionId", List.of("invalid"))).toString());
    }

    @Test
    void mapsMigratedPagesToTheirRoleSpecificWorkspaceRoutes() {
        assertEquals("/app/#/workspace/system", redirects.destination("settings", Map.of()).toString());
        assertEquals("/app/#/workspace/users", redirects.destination("users", Map.of()).toString());
        assertEquals("/app/#/workspace/faculty", redirects.destination("faculty", Map.of()).toString());
        assertEquals("/app/#/workspace/read-mark",
                redirects.destination("transcription", Map.of(), "EXAM_CONTROLLER").toString());
        assertEquals("/app/#/workspace/saved-results",
                redirects.destination("transcription", Map.of(), "SUPER_ADMIN").toString());
        assertEquals("/app/#/change-password", redirects.destination("change-password", Map.of()).toString());
    }

    @Test
    void redirectsOldPageRequestsToTheWorkspace() throws Exception {
        var mockMvc = MockMvcBuilders.standaloneSetup(redirects).build();
        mockMvc
                .perform(get("/question-paper.html").param("exam", "exam-1"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/app/#/workspace/question-papers?exam=exam-1"));

        Map<String, String> migratedRoutes = Map.of(
                "/settings.html", "/app/#/workspace/system",
                "/users.html", "/app/#/workspace/users",
                "/faculty.html", "/app/#/workspace/faculty",
                "/transcription.html", "/app/#/workspace/read-mark",
                "/change-password.html", "/app/#/change-password");
        for (Map.Entry<String, String> route : migratedRoutes.entrySet()) {
            mockMvc.perform(get(route.getKey()))
                    .andExpect(status().isFound())
                    .andExpect(header().string("Location", route.getValue()));
        }
    }
}

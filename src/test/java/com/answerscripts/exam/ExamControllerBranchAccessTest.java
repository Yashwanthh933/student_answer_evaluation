package com.answerscripts.exam;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ExamController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ExamControllerBranchAccessTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserAccountService userAccountService;
    @MockitoBean private ExamService examService;

    @Test
    void branchControllerCanListCreateAndUpdateExamRoutes() throws Exception {
        UUID examId = UUID.randomUUID();
        ExamService.ExamView exam = new ExamService.ExamView(examId, "Mid Term 1", ExamType.MID_TERM_1,
                Regulation.R23, "Mathematics", "subject-1", "MA101", "CSE", 1, 1, "2026-01-15",
                "OPEN", "branch-controller", "2026-01-01T00:00:00Z", null);
        when(examService.listExams("branch-controller", null)).thenReturn(List.of(exam));
        when(examService.subjectOfferings("branch-controller", Regulation.R23, null, null, null))
                .thenReturn(List.of());
        when(examService.create(any(), any())).thenReturn(exam);
        when(examService.update(any(), any(), any())).thenReturn(exam);
        var branch = user("branch-controller").roles("BRANCH_EXAM_CONTROLLER");
        String body = """
                {"examType":"MID_TERM_1","regulation":"R23","subjectMappingId":"subject-1",
                 "branch":"CSE","year":1,"semester":1,"examDate":"2026-01-15","status":"OPEN"}
                """;

        mockMvc.perform(get("/api/exams").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/exams/subject-offerings").param("regulation", "R23").with(branch))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/exams").with(branch).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/exams/{id}", examId).with(branch).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        verify(examService).create(org.mockito.ArgumentMatchers.eq("branch-controller"), any());
        verify(examService).subjectOfferings("branch-controller", Regulation.R23, null, null, null);
        verify(examService).update(org.mockito.ArgumentMatchers.eq("branch-controller"),
                org.mockito.ArgumentMatchers.eq(examId), any());
    }

    @Test
    void scannerCannotManageExams() throws Exception {
        mockMvc.perform(post("/api/exams").with(user("scanner").roles("SCANNER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"examType\":\"MID_TERM_1\"}"))
                .andExpect(status().isForbidden());
    }
}

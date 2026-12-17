package com.answerscripts.exam;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RollCallController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class RollCallAccessTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserAccountService userAccountService;
    @MockitoBean private RollCallService service;

    @Test
    void examControllerAndSuperAdminCanReadButScannerCannot() throws Exception {
        UUID examId = UUID.randomUUID();
        when(service.rollCall(examId, 0)).thenReturn(emptyRollCall(examId));

        mockMvc.perform(get("/api/roll-call/exams/{examId}", examId)
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/roll-call/exams/{examId}", examId)
                        .with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/roll-call/exams/{examId}", examId)
                        .with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentDetailsCanOnlyBeOpenedForRollCallRoles() throws Exception {
        UUID examId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(service.studentForExam(examId, studentId)).thenReturn(
                new RollCallService.StudentView(studentId, "R01", "Student One", "CSE", 1, "A"));

        mockMvc.perform(get("/api/roll-call/exams/{examId}/students/{studentId}", examId, studentId)
                        .with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/roll-call/exams/{examId}/students/{studentId}", examId, studentId)
                        .with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void rollCallHasNoWriteEndpoint() throws Exception {
        mockMvc.perform(post("/api/roll-call/exams/{examId}", UUID.randomUUID())
                        .with(csrf()).with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyExamControllerAndSuperAdminCanOpenRollCallPage() throws Exception {
        mockMvc.perform(get("/roll-call.html").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertNotEquals(
                        403, result.getResponse().getStatus()));
        mockMvc.perform(get("/roll-call.html").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertNotEquals(
                        403, result.getResponse().getStatus()));
        mockMvc.perform(get("/roll-call.html").with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
    }

    private static RollCallService.RollCallView emptyRollCall(UUID examId) {
        RollCallService.RollCallPage<RollCallService.StudentView> missing = new RollCallService.RollCallPage<>(
                0, 50, 0, List.of());
        RollCallService.RollCallPage<RollCallService.DuplicateView> duplicates = new RollCallService.RollCallPage<>(
                0, 50, 0, List.of());
        RollCallService.RollCallPage<RollCallService.UnlinkedView> unlinked = new RollCallService.RollCallPage<>(
                0, 50, 0, List.of());
        RollCallService.RollCallPage<RollCallService.OutsideView> outside = new RollCallService.RollCallPage<>(
                0, 50, 0, List.of());
        return new RollCallService.RollCallView(examId, "Exam", "CSE", 1, 0, 0,
                missing, duplicates, unlinked, outside);
    }
}

package com.answerscripts.student;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.student.StudentConfirmationService.ConfirmationPageView;
import com.answerscripts.student.StudentConfirmationService.StudentDetails;
import com.answerscripts.student.StudentLinkCorrectionService.CorrectionResult;
import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(controllers = {
        StudentController.class,
        StudentConfirmationController.class,
        StudentConfirmationPageController.class,
        StudentLinkCorrectionController.class
})
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class StudentAccessReviewTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private StudentService studentService;

    @MockitoBean
    private StudentConfirmationService confirmationService;

    @MockitoBean
    private StudentLinkCorrectionService correctionService;

    @Test
    void onlyExamControllerCanListOrImportStudents() throws Exception {
        for (var deniedUser : List.of(
                user("scanner-a").roles("SCANNER"),
                user("super-admin").roles("SUPER_ADMIN"))) {
            mockMvc.perform(get("/api/students").with(deniedUser)).andExpect(status().isForbidden());
            mockMvc.perform(get("/api/students/imports").with(deniedUser)).andExpect(status().isForbidden());
            mockMvc.perform(multipart("/api/students/imports")
                            .file(csvFile()).with(csrf()).with(deniedUser))
                    .andExpect(status().isForbidden());
        }

        when(studentService.listStudents("controller", null)).thenReturn(new StudentService.StudentListView(0, List.of()));
        when(studentService.listImports("controller")).thenReturn(List.of());
        when(studentService.importCsv(eq("controller"), any())).thenReturn(emptyImport());
        mockMvc.perform(get("/api/students").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/students/imports").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/students/imports").file(csvFile()).with(csrf())
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        verify(studentService).importCsv(eq("controller"), any());
    }

    @Test
    void scannerCanSeeStudentDetailsOnlyForTheirOwnConfirmation() throws Exception {
        UUID submissionId = UUID.randomUUID();
        StudentDetails student = new StudentDetails(UUID.randomUUID(), "R25CS001", "Test Student", "CSE", 1, "A");
        ConfirmationPageView page = new ConfirmationPageView(submissionId, "Mid Term", "CSE", 1,
                "/api/submissions/" + submissionId + "/pages/1/image", "SCANNED", student, false, false);
        when(confirmationService.page(submissionId, "scanner-a")).thenReturn(page);
        when(confirmationService.page(submissionId, "scanner-b"))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found."));

        mockMvc.perform(get("/api/submissions/{id}/student-confirmation", submissionId)
                        .with(user("scanner-a").roles("SCANNER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.rollNumber").value("R25CS001"));
        mockMvc.perform(get("/confirm-student.html").param("submissionId", submissionId.toString())
                        .with(user("scanner-a").roles("SCANNER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/submissions/{id}/student-confirmation", submissionId)
                        .with(user("scanner-b").roles("SCANNER")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/confirm-student.html").param("submissionId", submissionId.toString())
                        .with(user("scanner-b").roles("SCANNER")))
                .andExpect(status().isNotFound());
        verify(confirmationService, org.mockito.Mockito.times(2)).page(submissionId, "scanner-a");
        verify(confirmationService, org.mockito.Mockito.times(2)).page(submissionId, "scanner-b");
    }

    @Test
    void onlyExamControllerCanChangeAStudentLink() throws Exception {
        UUID submissionId = UUID.randomUUID();
        for (var deniedUser : List.of(
                user("scanner-a").roles("SCANNER"),
                user("super-admin").roles("SUPER_ADMIN"))) {
            mockMvc.perform(post("/api/submission-browser/submissions/{id}/student-link/correct", submissionId)
                            .with(csrf()).with(deniedUser)
                            .contentType("application/json")
                            .content("{\"rollNumber\":\"R25CS001\",\"confirmBranchYearMismatch\":false,\"confirmDuplicate\":false}"))
                    .andExpect(status().isForbidden());
        }

        StudentDetails student = new StudentDetails(UUID.randomUUID(), "R25CS001", "Test Student", "CSE", 1, "A");
        when(correctionService.correct(submissionId, "controller", "R25CS001", false, false))
                .thenReturn(new CorrectionResult(submissionId, true, student));
        mockMvc.perform(post("/api/submission-browser/submissions/{id}/student-link/correct", submissionId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER"))
                        .contentType("application/json")
                        .content("{\"rollNumber\":\"R25CS001\",\"confirmBranchYearMismatch\":false,\"confirmDuplicate\":false}"))
                .andExpect(status().isOk());
        verify(correctionService).correct(submissionId, "controller", "R25CS001", false, false);
    }

    private static MockMultipartFile csvFile() {
        return new MockMultipartFile("file", "students.csv", "text/csv",
                "Reg No,Branch\nR25CS001,CSE\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static StudentService.StudentImportView emptyImport() {
        return new StudentService.StudentImportView(UUID.randomUUID(), "controller", "2026-11-28T00:00:00Z",
                "students.csv", new StudentService.StudentImportResult(0, 0, 0, 0, List.of(), List.of()));
    }
}

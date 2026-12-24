package com.answerscripts.student;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.exam.ExamController;
import com.answerscripts.exam.ExamService;
import com.answerscripts.faculty.FacultyController;
import com.answerscripts.faculty.FacultyService;
import com.answerscripts.questionpaper.QuestionPaperUploadController;
import com.answerscripts.questionpaper.QuestionPaperUploadService;
import com.answerscripts.rubric.RubricController;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.submission.BranchSubmissionController;
import com.answerscripts.submission.BranchSubmissionService;
import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;

@WebMvcTest(controllers = {
        ExamController.class, StudentController.class, FacultyController.class, BranchSubmissionController.class,
        QuestionPaperUploadController.class, RubricController.class
})
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class BranchControllerAccessTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserAccountService userAccountService;
    @MockitoBean private ExamService examService;
    @MockitoBean private StudentService studentService;
    @MockitoBean private FacultyService facultyService;
    @MockitoBean private StudentRosterService rosterService;
    @MockitoBean private BranchSubmissionService branchSubmissionService;
    @MockitoBean private QuestionPaperUploadService questionPaperUploadService;
    @MockitoBean private RubricService rubricService;

    @Test
    void branchControllerCanOpenOnlyItsManagementRoutes() throws Exception {
        when(examService.controllerScope("branch-controller"))
                .thenReturn(new ExamService.ControllerScope(true, "CSE"));
        when(examService.referenceData("branch-controller"))
                .thenReturn(new ExamService.ReferenceData(List.of("CSE"), List.of(1, 2, 3, 4), List.of(1, 2)));
        when(examService.listExams("branch-controller", null)).thenReturn(List.of());
        when(studentService.listStudents("branch-controller", null))
                .thenReturn(new StudentService.StudentListView(0, List.of()));
        when(studentService.listImports("branch-controller")).thenReturn(List.of());
        when(facultyService.list("branch-controller")).thenReturn(List.of());
        when(facultyService.importCsv(eq("branch-controller"), any(MultipartFile.class)))
                .thenReturn(new FacultyService.FacultyImportResult("CSE", List.of(), List.of()));
        when(branchSubmissionService.exams("branch-controller", 1)).thenReturn(List.of());
        when(rubricService.listExams("branch-controller")).thenReturn(List.of());

        var branch = user("branch-controller").roles("BRANCH_EXAM_CONTROLLER");
        mockMvc.perform(get("/api/exams/controller-scope").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/exams/reference-data").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/exams").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/students").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/students/imports").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/faculty").with(branch)).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/faculty/imports")
                        .file(new MockMultipartFile(
                                "file", "faculty.csv", "text/csv", "username,display_name,department\n".getBytes()))
                        .with(branch).with(csrf()))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/branch-submissions/exams?year=1").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/question-papers/exams").with(branch)).andExpect(status().isOk());
        mockMvc.perform(get("/api/rubrics/exams").with(branch)).andExpect(status().isOk());
    }

    @Test
    void branchControllerCannotUseGlobalReviewOrProcessingRoutes() throws Exception {
        var branch = user("branch-controller").roles("BRANCH_EXAM_CONTROLLER");
        mockMvc.perform(get("/api/submission-browser/submissions").with(branch)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/processing/jobs").with(branch)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/marking/submissions").with(branch)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/review-assignments/exams/00000000-0000-0000-0000-000000000001").with(branch))
                .andExpect(status().isForbidden());
    }

    @Test
    void globalRolesCannotOpenBranchOnlyFacultyAndSubmissionPages() throws Exception {
        for (var role : List.of("EXAM_CONTROLLER", "SUPER_ADMIN", "SCANNER", "FACULTY")) {
            var user = user("user-" + role).roles(role);
            mockMvc.perform(get("/api/faculty").with(user)).andExpect(status().isForbidden());
            mockMvc.perform(multipart("/api/faculty/imports")
                            .file(new MockMultipartFile(
                                    "file", "faculty.csv", "text/csv", "username,display_name,department\n".getBytes()))
                            .with(user).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/branch-submissions/exams?year=1").with(user))
                    .andExpect(status().isForbidden());
        }
    }
}

package com.answerscripts.review;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.exam.ExamService;
import com.answerscripts.submission.ImageUploadService;
import com.answerscripts.submission.SubmissionUploadController;
import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        ReviewAssignmentController.class, MyReviewsController.class, FacultyReviewController.class,
        FinalMarksController.class, SubmissionUploadController.class
})
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ReviewAssignmentAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private ReviewAssignmentService service;

    @MockitoBean
    private FacultyReviewService facultyReviewService;

    @MockitoBean
    private FinalMarksService finalMarksService;

    @MockitoBean
    private ExamService examService;

    @MockitoBean
    private ImageUploadService imageUploadService;

    @Test
    void onlyExamControllerCanReadOrChangeExamAssignments() throws Exception {
        UUID examId = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        String distributeBody = "{\"facultyUserIds\":[\"" + UUID.randomUUID() + "\"]}";
        String reassignBody = "{\"facultyUserId\":\"" + UUID.randomUUID() + "\"}";

        for (String role : List.of("SCANNER", "SUPER_ADMIN", "FACULTY")) {
            mockMvc.perform(get("/api/review-assignments/exams/{examId}", examId)
                            .with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/review-assignments/exams/{examId}/distribute", examId)
                            .with(csrf()).with(user("viewer").roles(role))
                            .contentType(MediaType.APPLICATION_JSON).content(distributeBody))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/review-assignments/exams/{examId}/submissions/{submissionId}", examId, submissionId)
                            .with(csrf()).with(user("viewer").roles(role))
                            .contentType(MediaType.APPLICATION_JSON).content(reassignBody))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    void facultySeesOnlyTheSignedInAccountsReviewListWithoutIdentityFields() throws Exception {
        var result = new ReviewAssignmentService.ReviewPage<>(0, 50, 1, 1, List.of(
                new ReviewAssignmentService.MyReviewItem("submission-number", "Mid exam", "Mathematics",
                        ReviewStatus.ASSIGNED)));
        when(service.myReviews("faculty-a", 0)).thenReturn(result);

        mockMvc.perform(get("/api/my-reviews?page=0").with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].submissionNumber").value("submission-number"))
                .andExpect(jsonPath("$.items[0].examName").value("Mid exam"))
                .andExpect(jsonPath("$.items[0].subjectName").value("Mathematics"))
                .andExpect(jsonPath("$.items[0].status").value("ASSIGNED"))
                .andExpect(jsonPath("$.items[0].studentName").doesNotExist())
                .andExpect(jsonPath("$.items[0].rollNumber").doesNotExist())
                .andExpect(jsonPath("$.items[0].branch").doesNotExist())
                .andExpect(jsonPath("$.items[0].year").doesNotExist())
                .andExpect(jsonPath("$.items[0].section").doesNotExist());
        verify(service).myReviews("faculty-a", 0);
    }

    @Test
    void facultyCanGetCsrfTokenForRequiredPasswordChange() throws Exception {
        mockMvc.perform(get("/csrf").with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk());
    }

    @Test
    void onlyFacultyCanOpenMyReviewsPageAndEndpoint() throws Exception {
        for (String role : List.of("SCANNER", "EXAM_CONTROLLER", "SUPER_ADMIN")) {
            mockMvc.perform(get("/my-reviews.html").with(user("other").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/my-reviews").with(user("other").roles(role)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/my-reviews.html").with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/my-review.html").with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk());
        verifyNoInteractions(service);
    }

    @Test
    void onlyFacultyCanOpenReviewAndPageImageEndpoints() throws Exception {
        UUID submissionId = UUID.randomUUID();
        for (String role : List.of("SCANNER", "EXAM_CONTROLLER", "SUPER_ADMIN")) {
            mockMvc.perform(get("/my-review.html").with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/my-reviews/{id}", submissionId).with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/my-reviews/{id}/pages/1/image", submissionId)
                            .with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/my-reviews/{id}/marks", submissionId).with(csrf())
                            .with(user("viewer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"question\":\"Q1\",\"marks\":1,\"reason\":\"Correction\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/my-reviews/{id}/marks/batch", submissionId).with(csrf())
                            .with(user("viewer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                            .content("[{\"question\":\"Q1\",\"marks\":1}]"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(facultyReviewService);
    }

    @Test
    void facultyReviewResponseContainsMarksAndPagesWithoutIdentityFields() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var question = new FacultyReviewService.ReviewQuestion("Q1", "Answer text", BigDecimal.ONE,
                "Correct", BigDecimal.ONE, BigDecimal.ONE, MarkSource.AI, true);
        when(facultyReviewService.openReview(submissionId, "faculty-a"))
                .thenReturn(new FacultyReviewService.ReviewDetail(submissionId.toString(),
                        List.of(new FacultyReviewService.ReviewPage(1,
                                "/api/my-reviews/" + submissionId + "/pages/1/image")),
                        List.of(question), BigDecimal.ONE, BigDecimal.ONE, false, false, ReviewStatus.IN_REVIEW));

        mockMvc.perform(get("/api/my-reviews/{id}", submissionId).with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissionNumber").value(submissionId.toString()))
                .andExpect(jsonPath("$.choiceRulesApplied").value(false))
                .andExpect(jsonPath("$.questions[0].transcribedText").value("Answer text"))
                .andExpect(jsonPath("$.questions[0].aiMarks").value(1))
                .andExpect(jsonPath("$.questions[0].countedUnderChoiceRules").value(true))
                .andExpect(jsonPath("$.studentName").doesNotExist())
                .andExpect(jsonPath("$.rollNumber").doesNotExist())
                .andExpect(jsonPath("$.branch").doesNotExist())
                .andExpect(jsonPath("$.year").doesNotExist())
                .andExpect(jsonPath("$.section").doesNotExist());
        verify(facultyReviewService).openReview(submissionId, "faculty-a");
    }

    @Test
    void facultyPageImageLookupUsesTheSignedInFacultyAccount() throws Exception {
        UUID submissionId = UUID.randomUUID();
        when(facultyReviewService.pageImage(submissionId, 1, "faculty-a"))
                .thenReturn(new FacultyReviewService.PageImage("image/png", new ByteArrayResource(new byte[]{1, 2})));

        mockMvc.perform(get("/api/my-reviews/{id}/pages/1/image", submissionId)
                        .with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentType("image/png"));
        verify(facultyReviewService).pageImage(submissionId, 1, "faculty-a");
    }

    @Test
    void facultyCanSubmitMarkChangeWithoutReason() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var detail = new FacultyReviewService.ReviewDetail(submissionId.toString(), List.of(), List.of(),
                BigDecimal.ONE, BigDecimal.ONE, false, false, ReviewStatus.IN_REVIEW);
        when(facultyReviewService.changeMark(submissionId, "faculty-a", "Q1", BigDecimal.ONE, null))
                .thenReturn(detail);

        mockMvc.perform(post("/api/my-reviews/{id}/marks", submissionId).with(csrf())
                        .with(user("faculty-a").roles("FACULTY")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q1\",\"marks\":1}"))
                .andExpect(status().isOk());
        verify(facultyReviewService).changeMark(submissionId, "faculty-a", "Q1", BigDecimal.ONE, null);
    }

    @Test
    void facultyCanSubmitMarkChangeWithReason() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var detail = new FacultyReviewService.ReviewDetail(submissionId.toString(), List.of(), List.of(),
                BigDecimal.ONE, BigDecimal.ONE, false, false, ReviewStatus.IN_REVIEW);
        when(facultyReviewService.changeMark(submissionId, "faculty-a", "Q1", new BigDecimal("1.25"),
                "Rechecked answer")).thenReturn(detail);

        mockMvc.perform(post("/api/my-reviews/{id}/marks", submissionId).with(csrf())
                        .with(user("faculty-a").roles("FACULTY")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q1\",\"marks\":\"1.25\",\"reason\":\"Rechecked answer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAwarded").value(1.0));
        verify(facultyReviewService).changeMark(submissionId, "faculty-a", "Q1", new BigDecimal("1.25"),
                "Rechecked answer");
    }

    @Test
    void facultyCanSubmitBatchMarks() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var result = new FinalMarksService.FinalResult(submissionId.toString(), List.of(),
                new BigDecimal("2.25"), new BigDecimal("6"), "faculty-a", "now", List.of(), false, true);
        List<FacultyReviewService.BatchMark> marks = List.of(
                new FacultyReviewService.BatchMark("Q1", new BigDecimal("1.25")),
                new FacultyReviewService.BatchMark("Q2", BigDecimal.ONE));
        when(facultyReviewService.changeMarks(submissionId, "faculty-a", marks)).thenReturn(result);

        mockMvc.perform(post("/api/my-reviews/{id}/marks/batch", submissionId).with(csrf())
                        .with(user("faculty-a").roles("FACULTY")).contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"question\":\"Q1\",\"marks\":\"1.25\"},"
                                + "{\"question\":\"Q2\",\"marks\":1}]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAwarded").value(2.25))
                .andExpect(jsonPath("$.totalMaximum").value(6))
                .andExpect(jsonPath("$.facultyView").value(true));
        verify(facultyReviewService).changeMarks(submissionId, "faculty-a", marks);
    }

    @Test
    void finalResultIsReadableByAllReviewRolesAndSuperAdminGetsNoCorrectionCapability() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var result = new FinalMarksService.FinalResult(submissionId.toString(),
                List.of(new FinalMarksService.FinalMarkView("Q1", BigDecimal.ONE, BigDecimal.ONE, true)),
                BigDecimal.ONE, BigDecimal.ONE, "faculty-a", "2026-12-04T10:00:00Z", List.of(), false, false);
        when(finalMarksService.finalResult(submissionId, "admin", "SUPER_ADMIN")).thenReturn(result);

        mockMvc.perform(get("/review-result.html").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/review-results/{id}", submissionId).with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAwarded").value(1))
                .andExpect(jsonPath("$.canCorrect").value(false))
                .andExpect(jsonPath("$.marks[0].question").value("Q1"));
        verify(finalMarksService).finalResult(submissionId, "admin", "SUPER_ADMIN");
    }

    @Test
    void facultyFinalResultResponseContainsNoStudentIdentity() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var result = new FinalMarksService.FinalResult(submissionId.toString(),
                List.of(new FinalMarksService.FinalMarkView("Q1", BigDecimal.ONE, BigDecimal.ONE, true)),
                BigDecimal.ONE, BigDecimal.ONE, "faculty-a", "2026-12-04T10:00:00Z", List.of(), false, true);
        when(finalMarksService.finalResult(submissionId, "faculty-a", "FACULTY")).thenReturn(result);

        mockMvc.perform(get("/api/review-results/{id}", submissionId)
                        .with(user("faculty-a").roles("FACULTY")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").doesNotExist())
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.rollNumber").doesNotExist())
                .andExpect(jsonPath("$.branch").doesNotExist())
                .andExpect(jsonPath("$.year").doesNotExist())
                .andExpect(jsonPath("$.section").doesNotExist());
        verify(finalMarksService).finalResult(submissionId, "faculty-a", "FACULTY");
    }

    @Test
    void onlyFacultyCanApproveAndOnlyExamControllerCanCorrectFinalMarks() throws Exception {
        UUID submissionId = UUID.randomUUID();
        String correctionBody = "{\"question\":\"Q1\",\"marks\":1,\"reason\":\"Correction\"}";
        for (String role : List.of("SCANNER", "EXAM_CONTROLLER", "SUPER_ADMIN")) {
            mockMvc.perform(post("/api/my-reviews/{id}/approve", submissionId).with(csrf())
                            .with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
        }
        for (String role : List.of("SCANNER", "FACULTY", "SUPER_ADMIN")) {
            mockMvc.perform(post("/api/review-results/{id}/marks", submissionId).with(csrf())
                            .with(user("viewer").roles(role)).contentType(MediaType.APPLICATION_JSON)
                            .content(correctionBody))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(finalMarksService);
    }

    @Test
    void examControllerCanCorrectFinalMarksAndCorrectionRequiresAReason() throws Exception {
        UUID submissionId = UUID.randomUUID();
        var result = new FinalMarksService.FinalResult(submissionId.toString(),
                List.of(new FinalMarksService.FinalMarkView("Q1", BigDecimal.ONE, BigDecimal.ONE, true)),
                BigDecimal.ONE, BigDecimal.ONE, "faculty-a", "2026-12-04T10:00:00Z", List.of(), true, false);
        when(finalMarksService.correctMark(submissionId, "controller", "Q1", BigDecimal.ONE, "Checked answer"))
                .thenReturn(result);

        mockMvc.perform(post("/api/review-results/{id}/marks", submissionId).with(csrf())
                        .with(user("controller").roles("EXAM_CONTROLLER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q1\",\"marks\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/review-results/{id}/marks", submissionId).with(csrf())
                        .with(user("controller").roles("EXAM_CONTROLLER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q1\",\"marks\":1,\"reason\":\"Checked answer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canCorrect").value(true));
        verify(finalMarksService).correctMark(submissionId, "controller", "Q1", BigDecimal.ONE, "Checked answer");
    }

    @Test
    void scannerCannotLoadFinalResult() throws Exception {
        UUID submissionId = UUID.randomUUID();
        mockMvc.perform(get("/review-result.html").with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/review-results/{id}", submissionId).with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(finalMarksService);
    }

    @Test
    void facultyCannotOpenStudentIdentityExamSetupOrMarkingPages() throws Exception {
        for (String path : List.of(
                "/browse.html", "/submissions.html", "/api/submissions",
                "/exams.html", "/api/exams", "/question-paper.html", "/api/question-papers/exams",
                "/students.html", "/api/students", "/users.html", "/api/users",
                "/settings.html", "/api/settings", "/transcription.html",
                "/api/transcriptions/submissions", "/api/marking/submissions/" + UUID.randomUUID() + "/inputs")) {
            mockMvc.perform(get(path).with(user("faculty-a").roles("FACULTY")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }
}

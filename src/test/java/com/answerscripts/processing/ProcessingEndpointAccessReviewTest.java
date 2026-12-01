package com.answerscripts.processing;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.marking.MarkingInputController;
import com.answerscripts.marking.MarkingInputService;
import com.answerscripts.marking.MarkingService;
import com.answerscripts.transcription.TranscriptionController;
import com.answerscripts.transcription.TranscriptionService;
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

@WebMvcTest(controllers = {
        ProcessingController.class,
        TranscriptionController.class,
        MarkingInputController.class
})
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ProcessingEndpointAccessReviewTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private ProcessingJobService processingJobService;

    @MockitoBean
    private TranscriptionService transcriptionService;

    @MockitoBean
    private MarkingInputService markingInputService;

    @MockitoBean
    private MarkingService markingService;

    @Test
    void scannerCannotViewProcessingOrQueueOrRetryJobs() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        for (String path : List.of(
                "/processing.html",
                "/api/processing/dashboard",
                "/api/processing/jobs",
                "/api/transcriptions/jobs/" + jobId)) {
            mockMvc.perform(get(path).with(user("scanner").roles("SCANNER")))
                    .andExpect(status().isForbidden());
        }

        refuseQueueAndRetry("scanner", "SCANNER", submissionId, jobId);
        verifyNoInteractions(processingJobService);
    }

    @Test
    void superAdminCanReviewJobsButCannotQueueOrRetryThem() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        when(processingJobService.getJob(jobId)).thenReturn(job(jobId, submissionId));
        when(processingJobService.dashboard()).thenReturn(new ProcessingJobService.DashboardView(
                new ProcessingJobRepository.ProcessingStatusCounts(0, 0, 1, 0), List.of()));
        when(processingJobService.listJobs(null, null, null, 0))
                .thenReturn(new ProcessingJobService.JobsPageView(0, 50, 1, List.of()));

        mockMvc.perform(get("/processing.html").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/dashboard").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/jobs").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/transcriptions/jobs/{jobId}", jobId)
                        .with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        refuseQueueAndRetry("admin", "SUPER_ADMIN", submissionId, jobId);
        verify(processingJobService, never()).queueRead(any(), anyString());
        verify(processingJobService, never()).queueMark(any(), any(), any(), anyString());
        verify(processingJobService, never()).retryFailedJob(any(), anyString());
    }

    @Test
    void examControllerCanReviewQueueAndRetryJobs() throws Exception {
        UUID submissionId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID paperId = UUID.randomUUID();
        when(processingJobService.getJob(jobId)).thenReturn(job(jobId, submissionId));
        when(processingJobService.dashboard()).thenReturn(new ProcessingJobService.DashboardView(
                new ProcessingJobRepository.ProcessingStatusCounts(0, 0, 1, 0), List.of()));
        when(processingJobService.listJobs(null, null, null, 0))
                .thenReturn(new ProcessingJobService.JobsPageView(0, 50, 1, List.of()));
        when(processingJobService.queueRead(submissionId, "controller"))
                .thenReturn(job(UUID.randomUUID(), submissionId));
        when(processingJobService.queueMark(submissionId, ProcessingMarkMode.NO_RUBRIC, paperId, "controller"))
                .thenReturn(job(UUID.randomUUID(), submissionId));
        when(processingJobService.queueMark(submissionId, ProcessingMarkMode.RUBRIC, paperId, "controller"))
                .thenReturn(job(UUID.randomUUID(), submissionId));
        when(processingJobService.retryFailedJob(jobId, "controller"))
                .thenReturn(job(UUID.randomUUID(), submissionId));

        mockMvc.perform(get("/processing.html").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/dashboard").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/jobs").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/transcriptions/jobs/{jobId}", jobId)
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/transcriptions/submissions/{id}/read", submissionId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marking/submissions/{id}/runs", submissionId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionPaperId\":\"" + paperId + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marking/submissions/{id}/rubric-runs", submissionId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionPaperId\":\"" + paperId + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/processing/jobs/{jobId}/retry", jobId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());

        verify(processingJobService).queueRead(submissionId, "controller");
        verify(processingJobService).queueMark(submissionId, ProcessingMarkMode.NO_RUBRIC, paperId, "controller");
        verify(processingJobService).queueMark(submissionId, ProcessingMarkMode.RUBRIC, paperId, "controller");
        verify(processingJobService).retryFailedJob(jobId, "controller");
    }

    private void refuseQueueAndRetry(String username, String role, UUID submissionId, UUID jobId)
            throws Exception {
        mockMvc.perform(post("/api/transcriptions/submissions/{id}/read", submissionId)
                        .with(csrf()).with(user(username).roles(role)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/marking/submissions/{id}/runs", submissionId)
                        .with(csrf()).with(user(username).roles(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionPaperId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/marking/submissions/{id}/rubric-runs", submissionId)
                        .with(csrf()).with(user(username).roles(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionPaperId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/processing/jobs/{jobId}/retry", jobId)
                        .with(csrf()).with(user(username).roles(role)))
                .andExpect(status().isForbidden());
    }

    private ProcessingJobService.JobView job(UUID jobId, UUID submissionId) {
        return new ProcessingJobService.JobView(jobId, submissionId, ProcessingJobType.READ, null,
                ProcessingJobStatus.SUCCEEDED, 1, "now", "now", "now", null,
                UUID.randomUUID(), null, null, UUID.randomUUID(), "now");
    }
}

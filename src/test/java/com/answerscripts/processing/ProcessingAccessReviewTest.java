package com.answerscripts.processing;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

@WebMvcTest(controllers = ProcessingController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ProcessingAccessReviewTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private ProcessingJobService processingJobService;

    @Test
    void controllerAndSuperAdminCanViewProcessingButOnlyControllerCanRetry() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(processingJobService.dashboard()).thenReturn(new ProcessingJobService.DashboardView(
                new ProcessingJobRepository.ProcessingStatusCounts(1, 2, 3, 4), List.of()));
        when(processingJobService.listJobs(null, null, null, 0))
                .thenReturn(new ProcessingJobService.JobsPageView(0, 50, 0, List.of()));
        when(processingJobService.retryFailedJob(jobId, "controller")).thenReturn(
                new ProcessingJobService.JobView(UUID.randomUUID(), UUID.randomUUID(),
                        ProcessingJobType.READ, null, ProcessingJobStatus.QUEUED, 0,
                        "later", null, null, null, null, null, null, UUID.randomUUID(), "now"));

        mockMvc.perform(get("/api/processing/dashboard").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canRetry").value(true));
        mockMvc.perform(get("/processing.html").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/jobs").with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canRetry").value(true));

        mockMvc.perform(get("/api/processing/dashboard").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canRetry").value(false));
        mockMvc.perform(get("/processing.html").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/processing/jobs").with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.canRetry").value(false));
        mockMvc.perform(post("/api/processing/jobs/{jobId}/retry", jobId)
                        .with(csrf()).with(user("admin").roles("SUPER_ADMIN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/processing/dashboard").with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/processing/jobs").with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/processing.html").with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/processing/jobs/{jobId}/retry", jobId)
                        .with(csrf()).with(user("scanner").roles("SCANNER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/processing/jobs/{jobId}/retry", jobId)
                        .with(csrf()).with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        verify(processingJobService).retryFailedJob(jobId, "controller");
    }
}

package com.answerscripts.submission;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.storage.FileStorage;
import com.answerscripts.user.UserAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = SubmissionBrowseController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class SubmissionProcessingVisibilityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private SubmissionBrowseService browseService;

    @MockitoBean
    private SubmissionReadService submissionReadService;

    @MockitoBean
    private FileStorage fileStorage;

    @Test
    void processingDetailsAreVisibleToExamControllersAndHiddenFromScanners() throws Exception {
        UUID submissionId = UUID.randomUUID();
        SubmissionBrowseService.SubmissionListItem item = new SubmissionBrowseService.SubmissionListItem(
                submissionId, UUID.randomUUID(), "Midterm", "Math", "CSE", 1, 1,
                "paper.pdf", "Scanner", "scanner-a", 2, Instant.now(), "IDENTIFIED",
                "R25CS001", "CSE", 1, "A", false, false,
                "provider", "model", false, SubmissionProcessingStage.READ,
                SubmissionProcessingState.FAILED, "Plain failure reason", null);
        when(browseService.listPage(null, null, null, null, null, null, null, null, null, 0, 50))
                .thenReturn(new SubmissionBrowseService.SubmissionPage(0, 50, true, List.of(item)));
        when(browseService.listPage("scanner-a", null, null, null, null, null, null, null, null, 0, 50))
                .thenReturn(new SubmissionBrowseService.SubmissionPage(0, 50, true, List.of(item)));

        mockMvc.perform(get("/api/submission-browser/submissions")
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submissions[0].processingStage").value("READ"))
                .andExpect(jsonPath("$.submissions[0].processingState").value("FAILED"))
                .andExpect(jsonPath("$.submissions[0].processingFailureReason").value("Plain failure reason"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.hasNext").value(true));

        mockMvc.perform(get("/api/submission-browser/submissions")
                        .with(user("scanner-a").roles("SCANNER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Plain failure reason"))))
                .andExpect(content().string(not(containsString("WAITING_FOR_RUBRIC"))))
                .andExpect(content().string(not(containsString("processingStage"))))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50));
    }
}

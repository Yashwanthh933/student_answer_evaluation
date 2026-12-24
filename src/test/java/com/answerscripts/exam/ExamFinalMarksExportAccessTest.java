package com.answerscripts.exam;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

@WebMvcTest(ExamFinalMarksExportController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ExamFinalMarksExportAccessTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private UserAccountService userAccountService;
    @MockitoBean private ExamFinalMarksExportService service;

    @Test
    void onlyExamControllerCanReadExportSummariesAndDownloadCsv() throws Exception {
        UUID examId = UUID.randomUUID();
        for (String role : List.of("SCANNER", "SUPER_ADMIN", "FACULTY", "BRANCH_EXAM_CONTROLLER")) {
            mockMvc.perform(get("/api/exams/final-marks/export-summaries").with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/exams/{id}/final-marks.csv", examId).with(user("viewer").roles(role)))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);

        when(service.summaries()).thenReturn(List.of());
        when(service.export(examId)).thenReturn(new ExamFinalMarksExportService.CsvExport(new byte[0]));

        mockMvc.perform(get("/api/exams/final-marks/export-summaries")
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/exams/{id}/final-marks.csv", examId)
                        .with(user("controller").roles("EXAM_CONTROLLER")))
                .andExpect(status().isOk());
    }
}

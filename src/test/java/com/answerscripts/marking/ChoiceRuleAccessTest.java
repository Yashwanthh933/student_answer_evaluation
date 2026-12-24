package com.answerscripts.marking;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.SecurityConfiguration;
import com.answerscripts.rubric.RubricService.RubricUnit;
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

@WebMvcTest(controllers = ExamMarkingStructureController.class)
@Import(SecurityConfiguration.class)
@ImportAutoConfiguration(ServletWebSecurityAutoConfiguration.class)
class ChoiceRuleAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserAccountService userAccountService;

    @MockitoBean
    private ChoiceRuleService choiceRuleService;

    @Test
    void examAndBranchControllersCanSaveChoiceRulesButOtherRolesCannot() throws Exception {
        UUID examId = UUID.randomUUID();
        String body = "{\"rulesText\":\"Q2, Q3: best 1\"}";
        for (String role : List.of("SCANNER", "SUPER_ADMIN")) {
            mockMvc.perform(put("/api/exams/{examId}/choice-rules", examId)
                            .with(csrf()).with(user("viewer").roles(role))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
        }

        for (String role : List.of("EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER")) {
            String username = role.equals("EXAM_CONTROLLER") ? "controller" : "branch-controller";
            when(choiceRuleService.saveRules(examId, "Q2, Q3: best 1", username))
                    .thenReturn(new ChoiceRuleService.ExamMarkingStructure(examId, "Exam", true,
                            List.of(new RubricUnit("Q2", java.math.BigDecimal.ONE)),
                            "Q2, Q3: best 1", List.of(), List.of()));
            mockMvc.perform(put("/api/exams/{examId}/choice-rules", examId)
                            .with(csrf()).with(user(username).roles(role))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
            verify(choiceRuleService).saveRules(examId, "Q2, Q3: best 1", username);
        }
    }
}

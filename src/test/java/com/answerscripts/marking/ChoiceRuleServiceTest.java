package com.answerscripts.marking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.transcription.TranscriptionService.Answer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class ChoiceRuleServiceTest {

    @Test
    void bestNCountsHighestAttemptedItemsAndComputesMaximumFromRubric() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.rulesText(examId)).thenReturn("Q2, Q3, Q4, Q5, Q6: best 3");
        ChoiceRuleService service = service(repository);
        String rubric = fiveQuestions();

        ChoiceRuleService.MarkingTotal total = service.summarize(examId, "rubric", rubric, List.of(
                mark("Q2", "2"), mark("Q3", "5"), mark("Q4", "4"), mark("Q5", "1"), mark("Q6", "6")),
                answers("Q2", "Q3", "Q4", "Q5", "Q6"));

        assertEquals(new BigDecimal("15"), total.awarded());
        assertEquals(new BigDecimal("18"), total.maximum());
        assertTrue(total.choiceRulesApplied());
        assertFalse(item(total, "Q2").counted());
        assertTrue(item(total, "Q3").counted());
        assertTrue(item(total, "Q4").counted());
        assertFalse(item(total, "Q5").counted());
        assertTrue(item(total, "Q6").counted());
    }

    @Test
    void noChoiceRuleUsesSimpleRubricSumAndReportsThatRulesWereNotApplied() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.rulesText(examId)).thenReturn("");
        ChoiceRuleService service = service(repository);

        ChoiceRuleService.MarkingTotal total = service.summarize(examId, "rubric", "Q1 (5 marks)\nQ2 (7 marks)",
                List.of(mark("Q1", "3"), mark("Q2", "4")), answers("Q1", "Q2"));

        assertEquals(new BigDecimal("7"), total.awarded());
        assertEquals(new BigDecimal("12"), total.maximum());
        assertFalse(total.choiceRulesApplied());
    }

    @Test
    void deepLearningBestThreeUsesChoiceAdjustedMaximum() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.rulesText(examId)).thenReturn("Q2,Q3,Q4,Q5,Q6: best 3");
        ChoiceRuleService service = service(repository);

        ChoiceRuleService.MarkingTotal total = service.summarize(examId, "rubric", """
                Q2 (6 marks)
                Q3 (6 marks)
                Q4 (6 marks)
                Q5 (6 marks)
                Q6 (12 marks)
                """, List.of(mark("Q2", "3"), mark("Q3", "4"), mark("Q4", "5"), mark("Q5", "2"),
                mark("Q6", "6")), answers("Q2", "Q3", "Q4", "Q5", "Q6"));

        assertEquals(new BigDecimal("15"), total.awarded());
        assertEquals(new BigDecimal("24"), total.maximum());
        assertTrue(total.choiceRulesApplied());
    }

    @Test
    void firstNUsesRubricOrderAndGroupsSubpartUnitsUnderAnAlternative() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.rulesText(examId)).thenReturn("Q11b, Q11a: first 1");
        ChoiceRuleService service = service(repository);
        String rubric = """
                Q11a(i) (6 marks)
                Q11a(ii) (6 marks)
                Q11b (12 marks)
                """;

        ChoiceRuleService.MarkingTotal total = service.summarize(examId, "rubric", rubric, List.of(
                mark("Q11a(i)", "4"), mark("Q11a(ii)", "4"), mark("Q11b", "9")),
                answers("Q11a(i)", "Q11b"));

        assertEquals(new BigDecimal("8"), total.awarded());
        assertEquals(new BigDecimal("12"), total.maximum());
        assertTrue(item(total, "Q11a").counted());
        assertFalse(item(total, "Q11b").counted());
    }

    @Test
    void mapsGroupedChoiceStatusBackToRubricSubparts() {
        ChoiceRuleService service = service(mock(ChoiceRuleRepository.class));
        List<ChoiceRuleService.ScoredItem> items = List.of(
                new ChoiceRuleService.ScoredItem("Q11a", new BigDecimal("8"), new BigDecimal("12"), true, true),
                new ChoiceRuleService.ScoredItem("Q11b", BigDecimal.ZERO, new BigDecimal("12"), true, false));

        assertTrue(service.labelCovers("Q11a", "Q11a(i)"));
        assertFalse(service.labelCovers("Q11a", "Q11b"));
        assertTrue(service.questionCounts("Q11a(i)", items));
        assertFalse(service.questionCounts("Q11b", items));
    }

    @Test
    void aQuestionNumberDoesNotMatchLongerNumbersAndMissingCompulsoryUnitsAreZero() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.rulesText(examId)).thenReturn("Q1: best 1");
        ChoiceRuleService service = service(repository);

        ChoiceRuleService.MarkingTotal total = service.summarize(examId, "rubric", """
                Q1 (1 mark)
                Q10 (10 marks)
                Q11 (11 marks)
                """, List.of(mark("Q1", "0.5"), mark("Q11", "10")), answers("Q1", "Q11"));

        assertEquals(new BigDecimal("10.5"), total.awarded());
        assertEquals(new BigDecimal("22"), total.maximum());
        assertTrue(item(total, "Q10").counted());
        assertEquals(BigDecimal.ZERO, item(total, "Q10").awarded());
    }

    @Test
    void savesRulesAndReturnsWarningsForUnknownRepeatedAndOversizedItems() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        BranchScopeService branchScopeService = mock(BranchScopeService.class);
        String rubric = "Q2 (1 mark)\nQ3 (1 mark)";
        String rules = "Q99, Q2: best 3\nQ2: first 2";
        var before = new ChoiceRuleRepository.ExamRuleRow(examId, "Exam", rubric, null);
        var after = new ChoiceRuleRepository.ExamRuleRow(examId, "Exam", rubric, rules);
        when(repository.examRules(examId)).thenReturn(before, after);
        when(repository.enabledUserId("controller")).thenReturn(userId);
        ChoiceRuleService service = service(repository, branchScopeService);

        ChoiceRuleService.ExamMarkingStructure saved = service.saveRules(examId, rules, "controller");

        verify(repository).save(examId, rules, userId);
        verify(branchScopeService).requireExamAccess("controller", examId);
        assertTrue(saved.choiceRuleWarnings().stream().anyMatch(message -> message.contains("Q99")));
        assertTrue(saved.choiceRuleWarnings().stream().anyMatch(message -> message.contains("more than one")));
        assertTrue(saved.choiceRuleWarnings().stream().anyMatch(message -> message.contains("lists only 2")));
    }

    @Test
    void rejectsMalformedRuleTextWithoutSaving() {
        ChoiceRuleRepository repository = mock(ChoiceRuleRepository.class);
        UUID examId = UUID.randomUUID();
        when(repository.examRules(examId)).thenReturn(
                new ChoiceRuleRepository.ExamRuleRow(examId, "Exam", "Q1 (1 mark)", null));
        ChoiceRuleService service = service(repository);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.saveRules(examId, "Q1: best zero", "controller"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).save(any(), any(), any());
    }

    private ChoiceRuleService service(ChoiceRuleRepository repository) {
        return service(repository, mock(BranchScopeService.class));
    }

    private ChoiceRuleService service(ChoiceRuleRepository repository, BranchScopeService branchScopeService) {
        return new ChoiceRuleService(repository, new RubricService(mock(JdbcTemplate.class)), branchScopeService);
    }

    private String fiveQuestions() {
        return "Q2 (6 marks)\nQ3 (6 marks)\nQ4 (6 marks)\nQ5 (6 marks)\nQ6 (6 marks)";
    }

    private MarkingService.MarkRow mark(String label, String awarded) {
        return new MarkingService.MarkRow(label, new BigDecimal("100"), new BigDecimal(awarded), "test");
    }

    private List<Answer> answers(String... labels) {
        return java.util.Arrays.stream(labels).map(label -> new Answer(label, "answer text")).toList();
    }

    private ChoiceRuleService.ScoredItem item(ChoiceRuleService.MarkingTotal total, String label) {
        return total.items().stream().filter(item -> item.label().equals(label)).findFirst().orElseThrow();
    }
}

package com.answerscripts.rubric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class RubricStructureTest {

    @Test
    void readsQuestionAlternativesAndBracketedSubpartsAsScoredUnits() {
        RubricService service = new RubricService(mock(JdbcTemplate.class));

        RubricService.RubricAnalysis result = service.analyzeRubric("""
                Q1a (1 mark)
                - Defines the term: 1
                Q11a(i) (6 marks)
                - Explains the first part: 6
                Q11a(ii) (6 marks)
                - Explains the second part: 6
                """);

        assertEquals(List.of("Q1a", "Q11a(i)", "Q11a(ii)"), result.questionNumbers());
        assertEquals(List.of(
                new RubricService.RubricUnit("Q1a", new BigDecimal("1")),
                new RubricService.RubricUnit("Q11a(i)", new BigDecimal("6")),
                new RubricService.RubricUnit("Q11a(ii)", new BigDecimal("6"))), result.units());
        assertTrue(result.warnings().isEmpty());
    }
}

package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.marking.ChoiceRuleService;
import com.answerscripts.rubric.RubricService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class ExamServiceBranchScopeTest {

    @Test
    void subjectOfferingsDefaultToTheAssignedBranchWhenTheRequestOmitsIt() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BranchScopeService scope = mock(BranchScopeService.class);
        SubjectCatalogService catalog = mock(SubjectCatalogService.class);
        ExamService service = new ExamService(jdbc, mock(ObjectMapper.class), catalog,
                mock(ChoiceRuleService.class), scope, "config/reference-data.json");
        when(scope.branchForController("branch-controller")).thenReturn("CSE");
        List<SubjectCatalogService.SubjectOffering> offerings = List.of(
                new SubjectCatalogService.SubjectOffering("cse-1", Regulation.R23, "CSE", 1, 1,
                        "Mathematics", "MA101"));
        when(catalog.options(Regulation.R23, "CSE", null, null)).thenReturn(offerings);

        assertEquals(offerings, service.subjectOfferings("branch-controller", Regulation.R23, null, null, null));

        verify(catalog).options(Regulation.R23, "CSE", null, null);
        verify(scope, never()).requireBranch("branch-controller", null);
    }

    @Test
    void subjectOfferingsRejectAnExplicitDifferentBranch() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BranchScopeService scope = mock(BranchScopeService.class);
        SubjectCatalogService catalog = mock(SubjectCatalogService.class);
        ExamService service = new ExamService(jdbc, mock(ObjectMapper.class), catalog,
                mock(ChoiceRuleService.class), scope, "config/reference-data.json");
        when(scope.branchForController("branch-controller")).thenReturn("CSE");
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "This account can manage only its assigned branch."))
                .when(scope).requireBranch("branch-controller", "ECE");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.subjectOfferings("branch-controller", Regulation.R23, "ECE", null, null));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(catalog);
    }

    @Test
    void listUsesOnlyTheSignedInBranchFilter() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BranchScopeService scope = mock(BranchScopeService.class);
        ChoiceRuleService choiceRules = mock(ChoiceRuleService.class);
        ExamService service = service(jdbc, scope, choiceRules);
        when(scope.branchForController("branch-controller")).thenReturn("CSE");
        when(jdbc.query(anyString(), anyRowMapper(), any(Object[].class))).thenReturn(List.of());
        when(choiceRules.listExamStructures()).thenReturn(List.of());

        assertTrue(service.listExams("branch-controller", null).isEmpty());

        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.ArgumentCaptor<Object[]> parameters = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).query(sql.capture(), anyRowMapper(), parameters.capture());
        assertTrue(sql.getValue().contains("e.branch = ?"));
        assertArrayEquals(new Object[] {"CSE", "CSE", null, null}, parameters.getValue());
    }

    @Test
    void createRefusesARequestForAnotherBranchBeforeReadingOrWritingData() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BranchScopeService scope = mock(BranchScopeService.class);
        ExamService service = service(jdbc, scope, mock(ChoiceRuleService.class));
        when(scope.branchForController("branch-controller")).thenReturn("CSE");

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create("branch-controller", request("ECE")));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void updateChecksExamBranchBeforeLoadingOrChangingTheExam() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BranchScopeService scope = mock(BranchScopeService.class);
        ExamService service = service(jdbc, scope, mock(ChoiceRuleService.class));
        UUID examId = UUID.randomUUID();
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found."))
                .when(scope).requireExamAccess("branch-controller", examId);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.update("branch-controller", examId, request("CSE")));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(jdbc);
    }

    private static ExamService service(JdbcTemplate jdbc, BranchScopeService scope, ChoiceRuleService choiceRules) {
        return new ExamService(jdbc, mock(ObjectMapper.class), mock(SubjectCatalogService.class), choiceRules,
                scope, "config/reference-data.json");
    }

    private static ExamService.ExamRequest request(String branch) {
        return new ExamService.ExamRequest(ExamType.MID_TERM_1, Regulation.R23, "Mathematics", "subject-1",
                "MA101", branch, 1, 1, "2026-01-15", "OPEN", "2026-2027");
    }

    @SuppressWarnings("unchecked")
    private static RowMapper<ExamService.ExamView> anyRowMapper() {
        return (RowMapper<ExamService.ExamView>) any(RowMapper.class);
    }
}

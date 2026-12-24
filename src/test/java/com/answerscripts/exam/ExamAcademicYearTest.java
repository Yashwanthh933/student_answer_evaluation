package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.exception.DuplicateResourceException;
import com.answerscripts.marking.ChoiceRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class ExamAcademicYearTest {

    @Test
    void duplicateMappedExamReturnsConflictBeforeInsert() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        SubjectCatalogService catalog = catalog();
        ExamService service = service(jdbc, catalog);
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(true);

        DuplicateResourceException error = assertThrows(DuplicateResourceException.class,
                () -> service.create("controller", request("2026-2027")));

        assertEquals("An exam already exists for this subject and academic year.", error.getMessage());
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsAcademicYearsThatDoNotContainConsecutiveYears() {
        ExamService service = service(mock(JdbcTemplate.class), catalog());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.create("controller", request("2026-2028")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void translatesDatabaseUniquenessRaceToDuplicateConflict() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ExamService service = service(jdbc, catalog());
        when(jdbc.queryForObject(anyString(), eq(Boolean.class), any(Object[].class))).thenReturn(false);
        when(jdbc.query(anyString(), anyRowMapper(), any(Object[].class)))
                .thenReturn(List.of(UUID.randomUUID()));
        when(jdbc.update(anyString(), any(Object[].class)))
                .thenThrow(new DuplicateKeyException("uq_exams_academic_year_subject"));

        assertThrows(DuplicateResourceException.class,
                () -> service.create("controller", request("2026-2027")));
    }

    private static ExamService service(JdbcTemplate jdbc, SubjectCatalogService catalog) {
        return new ExamService(jdbc, new ObjectMapper(), catalog, mock(ChoiceRuleService.class),
                mock(BranchScopeService.class), "config/reference-data.json");
    }

    private static SubjectCatalogService catalog() {
        SubjectCatalogService catalog = mock(SubjectCatalogService.class);
        when(catalog.require("subject-1", Regulation.R23, "CSE", 1, 1))
                .thenReturn(new SubjectCatalogService.SubjectOffering(
                        "subject-1", Regulation.R23, "CSE", 1, 1, "Mathematics", "MA101"));
        return catalog;
    }

    private static ExamService.ExamRequest request(String academicYear) {
        return new ExamService.ExamRequest(ExamType.MID_TERM_1, Regulation.R23, "Mathematics", "subject-1",
                "MA101", "CSE", 1, 1, "2026-09-15", "OPEN", academicYear);
    }

    @SuppressWarnings("unchecked")
    private static RowMapper<UUID> anyRowMapper() {
        return (RowMapper<UUID>) any(RowMapper.class);
    }
}

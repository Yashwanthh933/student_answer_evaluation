package com.answerscripts.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.answerscripts.processing.ProcessingJobType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

class SubmissionBrowseServiceTest {

    @Test
    void listPageFetchesOneExtraRowToReportNextPage() {
        JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
        SubmissionBrowseService service = new SubmissionBrowseService(jdbcTemplate);
        when(jdbcTemplate.query(anyString(), anyRowMapper(), any(Object[].class)))
                .thenReturn(List.of(item(), item()));

        SubmissionBrowseService.SubmissionPage page = service.listPage(
                null, null, null, null, null, null, null, null, null, 3, 1);

        assertEquals(3, page.page());
        assertEquals(1, page.size());
        assertEquals(1, page.submissions().size());
        assertTrue(page.hasNext());
        verify(jdbcTemplate).query(org.mockito.ArgumentMatchers.argThat(sql ->
                sql.contains("LIMIT ? OFFSET ?")), anyRowMapper(), any(Object[].class));
    }

    @Test
    void rejectsInvalidPageAndSizeWithoutQueryingTheDatabase() {
        JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
        SubmissionBrowseService service = new SubmissionBrowseService(jdbcTemplate);

        ResponseStatusException negativePage = assertThrows(ResponseStatusException.class,
                () -> service.listPage(null, null, null, null, null, null, null, null, null, -1, 50));
        ResponseStatusException oversizedPage = assertThrows(ResponseStatusException.class,
                () -> service.listPage(null, null, null, null, null, null, null, null, null, 0, 201));

        assertEquals(HttpStatus.BAD_REQUEST, negativePage.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, oversizedPage.getStatusCode());
        verifyNoInteractions(jdbcTemplate);
    }

    @SuppressWarnings("unchecked")
    private static RowMapper<SubmissionBrowseService.SubmissionListItem> anyRowMapper() {
        return (RowMapper<SubmissionBrowseService.SubmissionListItem>) any(RowMapper.class);
    }

    private static SubmissionBrowseService.SubmissionListItem item() {
        return new SubmissionBrowseService.SubmissionListItem(UUID.randomUUID(), UUID.randomUUID(), "Exam", "Math",
                "CSE", 1, 1, null, "Scanner", "scanner", 1, Instant.now(), "SCANNED", null, null, null, null,
                false, false, null, null, null, SubmissionProcessingStage.SCANNED, null, null, (ProcessingJobType) null);
    }
}

package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class RollCallServiceTest {

    @Mock private RollCallRepository repository;

    @Test
    void rejectsNegativePageBeforeReadingTheDatabase() {
        RollCallService service = new RollCallService(repository, new RollCallSettings(50));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.rollCall(UUID.randomUUID(), -1));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(repository);
    }

    @Test
    void missingExamReturnsNotFound() {
        UUID examId = UUID.randomUUID();
        when(repository.exam(examId)).thenReturn(null);
        RollCallService service = new RollCallService(repository, new RollCallSettings(50));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.rollCall(examId, 0));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void studentLookupIsScopedToTheSelectedExam() {
        UUID examId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        when(repository.exam(examId)).thenReturn(new RollCallRepository.ExamRecord(examId, "Midterm", "CSE", 1));
        when(repository.studentForExam(examId, studentId)).thenReturn(
                new RollCallRepository.StudentRecord(studentId, "R01", "Student One", "CSE", 1, "A"));
        RollCallService service = new RollCallService(repository, new RollCallSettings(50));

        assertEquals("R01", service.studentForExam(examId, studentId).rollNumber());
    }

    @Test
    void returnsExpectedAndReceivedCountsAndPageMetadata() {
        UUID examId = UUID.randomUUID();
        when(repository.exam(examId)).thenReturn(new RollCallRepository.ExamRecord(examId, "Midterm", "CSE", 1));
        when(repository.expectedCount("CSE", 1)).thenReturn(20L);
        when(repository.receivedCount(examId)).thenReturn(15L);
        when(repository.missingCount("CSE", 1, examId)).thenReturn(7L);
        when(repository.duplicateCount(examId)).thenReturn(1L);
        when(repository.unlinkedCount(examId)).thenReturn(2L);
        when(repository.outsideCount(examId, "CSE", 1)).thenReturn(1L);
        when(repository.missingStudents("CSE", 1, examId, 2, 2)).thenReturn(List.of());
        when(repository.duplicates(examId, 2, 2)).thenReturn(List.of());
        when(repository.unlinkedSubmissions(examId, 2, 2)).thenReturn(List.of());
        when(repository.outsideStudents(examId, "CSE", 1, 2, 2)).thenReturn(List.of());
        RollCallService service = new RollCallService(repository, new RollCallSettings(2));

        RollCallService.RollCallView result = service.rollCall(examId, 1);

        assertEquals(20L, result.expectedCount());
        assertEquals(15L, result.receivedCount());
        assertEquals(7L, result.missingStudents().totalCount());
        assertEquals(1L, result.duplicates().totalCount());
        assertEquals(1, result.outsideStudents().page());
        assertEquals(2, result.outsideStudents().pageSize());
    }
}

package com.answerscripts.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ReviewAssignmentServiceTest {

    @Mock
    private ReviewAssignmentRepository repository;

    private ReviewAssignmentService service;

    @BeforeEach
    void setUp() {
        service = new ReviewAssignmentService(repository, new ReviewSettings(50));
    }

    @Test
    void distributesMarkedSubmissionsInOrderAcrossSelectedFaculty() {
        UUID examId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID firstFaculty = UUID.randomUUID();
        UUID secondFaculty = UUID.randomUUID();
        List<UUID> submissions = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        when(repository.lockExam(examId)).thenReturn(true);
        when(repository.enabledExamControllerId("controller")).thenReturn(actorId);
        when(repository.lockEnabledFacultyIds(List.of(firstFaculty, secondFaculty)))
                .thenReturn(List.of(secondFaculty, firstFaculty));
        when(repository.lockAssignableSubmissions(examId)).thenReturn(submissions);

        var result = service.distribute(examId, List.of(firstFaculty, secondFaculty), "controller");

        assertEquals(6, result.assignedCount());
        InOrder order = inOrder(repository);
        for (int index = 0; index < submissions.size(); index++) {
            order.verify(repository).insertAssignment(submissions.get(index),
                    index % 2 == 0 ? firstFaculty : secondFaculty, actorId);
        }
    }

    @Test
    void rejectsAnEmptyOrDuplicateFacultySelectionBeforeWriting() {
        UUID facultyId = UUID.randomUUID();

        ResponseStatusException empty = assertThrows(ResponseStatusException.class,
                () -> service.distribute(UUID.randomUUID(), List.of(), "controller"));
        ResponseStatusException duplicate = assertThrows(ResponseStatusException.class,
                () -> service.distribute(UUID.randomUUID(), List.of(facultyId, facultyId), "controller"));

        assertEquals(HttpStatus.BAD_REQUEST, empty.getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, duplicate.getStatusCode());
        verifyNoInteractions(repository);
    }

    @Test
    void refusesDisabledOrNonFacultyAccountsBeforeAssignment() {
        UUID examId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID facultyId = UUID.randomUUID();
        when(repository.lockExam(examId)).thenReturn(true);
        when(repository.enabledExamControllerId("controller")).thenReturn(actorId);
        when(repository.lockEnabledFacultyIds(List.of(facultyId))).thenReturn(List.of());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.distribute(examId, List.of(facultyId), "controller"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).lockAssignableSubmissions(examId);
        verify(repository, never()).insertAssignment(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void reassignsOneScriptAndKeepsTheOldAssignmentInactive() {
        UUID examId = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID oldFaculty = UUID.randomUUID();
        UUID newFaculty = UUID.randomUUID();
        UUID oldAssignment = UUID.randomUUID();
        var newRow = new ReviewAssignmentRepository.AssignmentRecord(
                submissionId, newFaculty, "faculty-b", "Faculty B", "2026-12-04T10:00:00Z", ReviewStatus.ASSIGNED);
        when(repository.lockExam(examId)).thenReturn(true);
        when(repository.enabledExamControllerId("controller")).thenReturn(actorId);
        when(repository.lockSubmissionInExam(submissionId, examId)).thenReturn(true);
        when(repository.lockActiveAssignment(submissionId))
                .thenReturn(new ReviewAssignmentRepository.ActiveAssignment(oldAssignment, oldFaculty));
        when(repository.lockEnabledFacultyIds(List.of(newFaculty))).thenReturn(List.of(newFaculty));
        when(repository.deactivateAssignment(oldAssignment)).thenReturn(true);
        when(repository.activeAssignment(submissionId)).thenReturn(newRow);

        var updated = service.reassign(examId, submissionId, newFaculty, "controller");

        assertEquals(newFaculty, updated.facultyId());
        InOrder order = inOrder(repository);
        order.verify(repository).deactivateAssignment(oldAssignment);
        order.verify(repository).insertReassignment(submissionId, newFaculty, actorId, oldAssignment);
    }

    @Test
    void myReviewsUsesOnlyTheSignedInFacultyAccountAndReturnsAssignedStatus() {
        UUID facultyId = UUID.randomUUID();
        var item = new ReviewAssignmentRepository.MyReviewRecord(
                UUID.randomUUID().toString(), "Mid exam", "Mathematics", ReviewStatus.ASSIGNED);
        when(repository.enabledFacultyId("faculty-a")).thenReturn(facultyId);
        when(repository.countMyReviews(facultyId)).thenReturn(1L);
        when(repository.myReviews(facultyId, 50, 0)).thenReturn(List.of(item));

        var page = service.myReviews("faculty-a", 0);

        assertEquals(List.of(new ReviewAssignmentService.MyReviewItem(
                item.submissionNumber(), item.examName(), item.subjectName(), ReviewStatus.ASSIGNED)), page.items());
        verify(repository).myReviews(facultyId, 50, 0);
    }
}

package com.answerscripts.questionpaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doNothing;

import java.io.ByteArrayOutputStream;
import java.util.UUID;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.storage.FileStorage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class QuestionPaperUploadServiceTest {

    @Test
    void rejectsPdfWithMoreThanFiftyPagesBeforeStoring() throws Exception {
        FileStorage fileStorage = org.mockito.Mockito.mock(FileStorage.class);
        JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
        BranchScopeService branchScopeService = org.mockito.Mockito.mock(BranchScopeService.class);
        UUID examId = UUID.randomUUID();
        doNothing().when(branchScopeService).requireExamAccess("controller", examId);

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            for (int page = 0; page < 51; page++) document.addPage(new PDPage());
            document.save(bytes);
        }
        MockMultipartFile paper = new MockMultipartFile("paper", "exam.pdf", "application/pdf", bytes.toByteArray());

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () ->
                new QuestionPaperUploadService(fileStorage, jdbcTemplate, branchScopeService)
                        .upload(paper, "controller", examId));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verifyNoInteractions(fileStorage, jdbcTemplate);
    }
}

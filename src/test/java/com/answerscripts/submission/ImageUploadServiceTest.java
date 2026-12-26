package com.answerscripts.submission;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;

import com.answerscripts.exam.ExamService;
import com.answerscripts.storage.FileStorage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.server.ResponseStatusException;

class ImageUploadServiceTest {

    @Test
    void acceptsImagesAtTheDimensionLimit() throws Exception {
        for (int[] dimensions : List.of(new int[] {6000, 1}, new int[] {1, 6000})) {
            FileStorage fileStorage = org.mockito.Mockito.mock(FileStorage.class);
            JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
            ExamService examService = org.mockito.Mockito.mock(ExamService.class);
            UUID examId = UUID.randomUUID();
            when(examService.requireOpenExamPaper(examId)).thenReturn(UUID.randomUUID());
            when(examService.enabledUserId("scanner")).thenReturn(UUID.randomUUID());
            when(fileStorage.store(any(InputStream.class), eq(".png"))).thenReturn("stored.png");

            String partName = "image-0123456789abcdef0123456789abcdef";
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(dimensions[0], dimensions[1], BufferedImage.TYPE_INT_RGB), "png", bytes);
            MockMultipartFile image = new MockMultipartFile(partName, "page.png", "image/png", bytes.toByteArray());
            LinkedMultiValueMap<String, org.springframework.web.multipart.MultipartFile> parts = new LinkedMultiValueMap<>();
            parts.add(partName, image);

            UUID submissionId = new ImageUploadService(fileStorage, jdbcTemplate, examService).upload(
                    examId, List.of(new PageUploadEntry(partName, 1)), parts, "scanner");

            assertNotNull(submissionId);
            verify(fileStorage).store(any(InputStream.class), eq(".png"));
        }
    }

    @Test
    void rejectsOversizedImageDimensionsBeforeStoring() throws Exception {
        FileStorage fileStorage = org.mockito.Mockito.mock(FileStorage.class);
        JdbcTemplate jdbcTemplate = org.mockito.Mockito.mock(JdbcTemplate.class);
        ExamService examService = org.mockito.Mockito.mock(ExamService.class);
        UUID examId = UUID.randomUUID();
        when(examService.requireOpenExamPaper(examId)).thenReturn(UUID.randomUUID());
        when(examService.enabledUserId("scanner")).thenReturn(UUID.randomUUID());

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(6001, 1, BufferedImage.TYPE_INT_RGB), "png", bytes);
        String partName = "image-0123456789abcdef0123456789abcdef";
        MockMultipartFile image = new MockMultipartFile(partName, "page.png", "image/png", bytes.toByteArray());
        LinkedMultiValueMap<String, org.springframework.web.multipart.MultipartFile> parts = new LinkedMultiValueMap<>();
        parts.add(partName, image);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, () ->
                new ImageUploadService(fileStorage, jdbcTemplate, examService).upload(
                        examId, List.of(new PageUploadEntry(partName, 1)), parts, "scanner"));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Each image must be no larger than 6000 by 6000 pixels.", error.getReason());
        verifyNoInteractions(fileStorage, jdbcTemplate);
    }
}

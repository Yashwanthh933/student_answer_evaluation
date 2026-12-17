package com.answerscripts.exam;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exams")
public class ExamFinalMarksExportController {

    private final ExamFinalMarksExportService service;

    public ExamFinalMarksExportController(ExamFinalMarksExportService service) {
        this.service = service;
    }

    @GetMapping("/final-marks/export-summaries")
    List<ExamFinalMarksExportService.ExportSummaryView> summaries() {
        return service.summaries();
    }

    @GetMapping("/{examId}/final-marks.csv")
    ResponseEntity<byte[]> export(@PathVariable UUID examId) {
        ExamFinalMarksExportService.CsvExport csv = service.export(examId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("final-marks-" + examId + ".csv").build().toString())
                .body(csv.content());
    }
}

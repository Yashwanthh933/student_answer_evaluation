package com.answerscripts.exam;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.answerscripts.exam.ExamFinalMarksExportRepository.ExportMarkRow;
import com.answerscripts.exam.ExamFinalMarksExportRepository.ExportSummary;
import com.answerscripts.rubric.RubricService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamFinalMarksExportService {

    private final ExamFinalMarksExportRepository repository;
    private final RubricService rubricService;

    public ExamFinalMarksExportService(
            ExamFinalMarksExportRepository repository,
            RubricService rubricService) {
        this.repository = repository;
        this.rubricService = rubricService;
    }

    @Transactional(readOnly = true)
    public List<ExportSummaryView> summaries() {
        return repository.summaries().stream()
                .map(summary -> new ExportSummaryView(summary.examId(), summary.finalizedCount(),
                        summary.finalizedWithoutStudentCount(), summary.notFinalizedCount()))
                .toList();
    }

    @Transactional(readOnly = true)
    public CsvExport export(UUID examId) {
        if (!repository.examExists(examId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");

        List<String> questionLabels = questionLabels(examId);
        List<SubmissionExport> submissions = submissions(repository.finalizedRows(examId));
        StringBuilder csv = new StringBuilder();
        List<String> header = new ArrayList<>(List.of(
                "Roll number", "Name", "Branch", "Year", "Section", "Total", "Maximum total"));
        header.addAll(questionLabels);
        header.add("Not counted");
        appendRow(csv, header);

        for (SubmissionExport submission : submissions) {
            List<String> fields = new ArrayList<>(List.of(
                    submission.rollNumber(), nullToEmpty(submission.name()), submission.branch(),
                    submission.year() == null ? "" : submission.year().toString(),
                    nullToEmpty(submission.section()), decimal(submission.total()), decimal(submission.maximum())));
            List<String> notCounted = new ArrayList<>();
            for (String label : questionLabels) {
                ExportMark mark = submission.marks().get(key(label));
                fields.add(mark == null ? "" : decimal(mark.marks()));
                if (mark != null && !mark.counted()) notCounted.add(label);
            }
            fields.add(String.join(", ", notCounted));
            appendRow(csv, fields);
        }
        return new CsvExport(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private List<String> questionLabels(UUID examId) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (String rubricText : repository.finalizedRubricSnapshots(examId)) {
            rubricService.analyzeRubric(rubricText).units().forEach(unit ->
                    labels.putIfAbsent(key(unit.label()), unit.label()));
        }
        return List.copyOf(labels.values());
    }

    private List<SubmissionExport> submissions(List<ExportMarkRow> rows) {
        Map<UUID, SubmissionBuilder> submissions = new LinkedHashMap<>();
        for (ExportMarkRow row : rows) {
            SubmissionBuilder submission = submissions.computeIfAbsent(row.submissionId(), ignored ->
                    new SubmissionBuilder(row.rollNumber(), row.name(), row.branch(), row.year(), row.section(),
                            row.total(), row.maximum()));
            if (row.question() != null && row.marks() != null) {
                submission.marks.putIfAbsent(key(row.question()), new ExportMark(row.marks(),
                        Boolean.TRUE.equals(row.counted())));
            }
        }
        return submissions.values().stream().map(SubmissionBuilder::build).toList();
    }

    private static void appendRow(StringBuilder csv, List<String> fields) {
        for (int index = 0; index < fields.size(); index++) {
            if (index > 0) csv.append(',');
            csv.append('"').append(safeSpreadsheetCell(fields.get(index)).replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    static String safeSpreadsheetCell(String value) {
        String cell = nullToEmpty(value);
        int first = 0;
        while (first < cell.length() && (cell.charAt(first) == ' ' || cell.charAt(first) == '\t')) {
            first++;
        }
        if (cell.startsWith("\t") || first < cell.length()
                && "=+-@\r\n".indexOf(cell.charAt(first)) >= 0) {
            return "'" + cell;
        }
        return cell;
    }

    private static String decimal(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }

    private static String key(String label) {
        return label.trim().toUpperCase(Locale.ROOT).replaceFirst("^Q", "");
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public record ExportSummaryView(UUID examId, long finalizedCount, long finalizedWithoutStudentCount,
                                    long notFinalizedCount) {}

    public record CsvExport(byte[] content) {}

    private record ExportMark(BigDecimal marks, boolean counted) {}

    private static final class SubmissionBuilder {
        private final String rollNumber;
        private final String name;
        private final String branch;
        private final Integer year;
        private final String section;
        private final BigDecimal total;
        private final BigDecimal maximum;
        private final Map<String, ExportMark> marks = new LinkedHashMap<>();

        private SubmissionBuilder(
                String rollNumber, String name, String branch, Integer year, String section,
                BigDecimal total, BigDecimal maximum) {
            this.rollNumber = rollNumber;
            this.name = name;
            this.branch = branch;
            this.year = year;
            this.section = section;
            this.total = total;
            this.maximum = maximum;
        }

        private SubmissionExport build() {
            return new SubmissionExport(rollNumber, name, branch, year, section, total, maximum, Map.copyOf(marks));
        }
    }

    private record SubmissionExport(String rollNumber, String name, String branch, Integer year,
                                    String section, BigDecimal total, BigDecimal maximum,
                                    Map<String, ExportMark> marks) {}
}

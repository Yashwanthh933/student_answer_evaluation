package com.answerscripts.marking;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.answerscripts.admin.ModelCredentialProvider;
import com.answerscripts.admin.ModelSettingsService;
import com.answerscripts.questionpaper.QuestionPaperUploadService;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.transcription.ModelRequestService;
import com.answerscripts.transcription.ModelRequestService.ModelRequestException;
import com.answerscripts.transcription.TranscriptionService;
import com.answerscripts.transcription.TranscriptionService.Answer;
import com.answerscripts.transcription.TranscriptionService.RunView;
import com.answerscripts.transcription.ReadFailureKind;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MarkingService {

    private static final int MAX_IMAGE_SIDE = 1600;
    private static final float PDF_RENDER_DPI = 150;

    private final JdbcTemplate jdbcTemplate;
    private final TranscriptionService transcriptionService;
    private final QuestionPaperUploadService questionPaperUploadService;
    private final ModelRequestService modelRequestService;
    private final RubricService rubricService;
    private final ChoiceRuleService choiceRuleService;
    private final ModelCredentialProvider credentialProvider;
    private final ObjectMapper objectMapper;
    private final Path instructionsFile;
    private final Path rubricInstructionsFile;

    public MarkingService(
            JdbcTemplate jdbcTemplate,
            TranscriptionService transcriptionService,
            QuestionPaperUploadService questionPaperUploadService,
            ModelRequestService modelRequestService,
            RubricService rubricService,
            ChoiceRuleService choiceRuleService,
            ModelCredentialProvider credentialProvider,
            ObjectMapper objectMapper,
            @Value("${app.marking.instructions-file}") String instructionsFile,
            @Value("${app.rubric-marking.instructions-file}") String rubricInstructionsFile) {
        this.jdbcTemplate = jdbcTemplate;
        this.transcriptionService = transcriptionService;
        this.questionPaperUploadService = questionPaperUploadService;
        this.modelRequestService = modelRequestService;
        this.rubricService = rubricService;
        this.choiceRuleService = choiceRuleService;
        this.credentialProvider = credentialProvider;
        this.objectMapper = objectMapper;
        this.instructionsFile = Path.of(instructionsFile);
        this.rubricInstructionsFile = Path.of(rubricInstructionsFile);
    }

    public MarkingOutcome markForJob(
            UUID submissionId, UUID questionPaperId, MarkingMode mode, UUID processingJobId,
            ModelSettingsService.ModelOption selected) {
        UUID completedRunId = successfulRunForJob(processingJobId);
        if (completedRunId != null) {
            return new MarkingOutcome(findRun(submissionId, completedRunId), null, null);
        }

        RunView reading = transcriptionService.latestSuccessfulReading(submissionId);
        if (reading == null) return failed(null, ReadFailureKind.PERMANENT, "Read the pages first");

        PaperSelection selection;
        try {
            selection = paperForSubmission(submissionId, questionPaperId);
        } catch (ResponseStatusException exception) {
            return failed(null, ReadFailureKind.PERMANENT, exception.getReason());
        }

        String rubricText = null;
        if (mode == MarkingMode.RUBRIC) {
            RubricSnapshot existingRubric = rubricSnapshotForJob(processingJobId);
            if (existingRubric != null) {
                rubricText = existingRubric.text();
            } else {
                RubricService.RubricView rubric = rubricService.getRubric(selection.examId());
                rubricText = rubric.saved() ? rubric.rubricText() : null;
            }
            if (rubricText == null || rubricText.isBlank()) {
                return failed(null, ReadFailureKind.PERMANENT, "Save a rubric for this exam first.");
            }
        }
        if (selected == null) return failed(null, ReadFailureKind.PERMANENT, "No AI model chosen.");
        return runMarking(submissionId, selection.paperId(), mode, rubricText,
                processingJobId, reading, selected);
    }

    public UUID resolveQuestionPaperForSubmission(UUID submissionId, UUID requestedPaperId) {
        return paperForSubmission(submissionId, requestedPaperId).paperId();
    }

    private UUID successfulRunForJob(UUID jobId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM marking_runs WHERE processing_job_id = ? AND succeeded = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), jobId);
        return runIds.isEmpty() ? null : runIds.getFirst();
    }

    private RubricSnapshot rubricSnapshotForJob(UUID jobId) {
        List<RubricSnapshot> snapshots = jdbcTemplate.query(
                "SELECT rubric_text FROM marking_runs WHERE processing_job_id = ? AND run_type = 'rubric'",
                (rs, row) -> new RubricSnapshot(rs.getString("rubric_text")), jobId);
        return snapshots.isEmpty() ? null : snapshots.getFirst();
    }

    private PaperSelection paperForSubmission(UUID submissionId, UUID requestedPaperId) {
        List<SubmissionExam> exams = jdbcTemplate.query("""
                SELECT e.id, e.name, s.question_paper_id
                FROM answer_submissions s JOIN exams e ON e.id = s.exam_id WHERE s.id = ?
                """, (rs, row) -> new SubmissionExam(rs.getObject("id", UUID.class), rs.getString("name"),
                rs.getObject("question_paper_id", UUID.class)), submissionId);
        if (exams.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission exam not found.");
        SubmissionExam exam = exams.get(0);
        UUID paperId;
        if (exam.name().equals("Unassigned (before Module 5)")) {
            if (requestedPaperId == null || !questionPaperUploadService.belongsToExam(exam.id(), requestedPaperId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a question paper for this older submission.");
            }
            paperId = requestedPaperId;
        } else if (exam.questionPaperId() != null) {
            if (!questionPaperUploadService.belongsToExam(exam.id(), exam.questionPaperId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The question paper saved with this submission is unavailable.");
            }
            paperId = exam.questionPaperId();
        } else {
            var current = questionPaperUploadService.currentForExam(exam.id());
            if (current == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload a question paper for this exam first.");
            paperId = current.id();
        }
        return new PaperSelection(exam.id(), paperId);
    }

    private MarkingOutcome runMarking(
            UUID submissionId, UUID questionPaperId, MarkingMode mode, String rubricText,
            UUID processingJobId, RunView reading, ModelSettingsService.ModelOption selected) {
        String runType = mode.runType();
        UUID runId = markingRunForJob(submissionId, processingJobId, reading.id(), questionPaperId,
                selected, runType, rubricText);
        String rawReply = null;
        try {
            if (!selected.canReadImages()) {
                return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                        "The selected model cannot read images. Choose an image-capable model in Model settings.");
            }

            String apiKey = credentialProvider.resolve(selected.apiKeyEnv()).orElse(null);
            if (apiKey == null) {
                return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                        "No API key configured for the selected model.");
            }

            Path selectedInstructions = mode == MarkingMode.RUBRIC ? rubricInstructionsFile : instructionsFile;
            String instructions = Files.readString(selectedInstructions);
            byte[] questionPaper = questionPaperUploadService.loadPdf(questionPaperId);
            List<byte[]> pageImages = renderQuestionPaper(questionPaper);
            String answersText = formatAnswers(reading.answers());
            rawReply = modelRequestService.markAnswers(
                    selected.provider(),
                    selected.modelName(),
                    selected.endpoint(),
                    apiKey,
                    instructions,
                    rubricText,
                    answersText,
                    pageImages);

            List<MarkRow> marks;
            List<String> unassigned;
            try {
                ParsedMarks parsed = parseMarks(rawReply);
                marks = mode == MarkingMode.RUBRIC
                        ? addNoRubricPrefixes(rubricText, parsed.marks())
                        : parsed.marks();
                unassigned = parsed.unassigned();
            } catch (InvalidModelReplyException exception) {
                return failRunOutcome(runId, rawReply, ReadFailureKind.RETRYABLE, exception.getMessage());
            }

            jdbcTemplate.update(
                    "UPDATE marking_runs SET succeeded = TRUE, raw_reply = ?, parsed_marks = ?::jsonb, "
                            + "unassigned = ?::jsonb, error_message = NULL WHERE id = ?",
                    rawReply,
                    marksJson(marks),
                    json(unassigned),
                    runId);
            return new MarkingOutcome(findRun(submissionId, runId), null, null);
        } catch (ModelRequestException exception) {
            return failRunOutcome(runId, rawReply,
                    exception.retryable() ? ReadFailureKind.RETRYABLE : ReadFailureKind.PERMANENT,
                    exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return failRunOutcome(runId, rawReply, ReadFailureKind.RETRYABLE,
                    "The model request was interrupted. You can try again.");
        } catch (IOException exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "Could not prepare the question paper or read the marking instructions file.");
        } catch (ResponseStatusException exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "Could not open the selected question paper. Choose it again and try again.");
        } catch (Exception exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "The marking request could not be completed. You can try again.");
        }
    }

    private UUID markingRunForJob(
            UUID submissionId, UUID jobId, UUID readingRunId, UUID questionPaperId,
            ModelSettingsService.ModelOption selected, String runType, String rubricText) {
        List<UUID> existing = jdbcTemplate.query(
                "SELECT id FROM marking_runs WHERE processing_job_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), jobId);
        if (!existing.isEmpty()) {
            UUID runId = existing.getFirst();
            jdbcTemplate.update("""
                    UPDATE marking_runs
                    SET reading_run_id = ?, question_paper_id = ?, provider = ?, model_name = ?,
                        started_at = CURRENT_TIMESTAMP, succeeded = FALSE, raw_reply = NULL,
                        parsed_marks = NULL, unassigned = NULL, error_message = NULL,
                        run_type = ?, rubric_text = ?
                    WHERE id = ?
                    """, readingRunId, questionPaperId, selected.provider(), selected.modelName(),
                    runType, rubricText, runId);
            return runId;
        }
        UUID runId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO marking_runs (id, submission_id, reading_run_id, question_paper_id,
                    provider, model_name, run_type, rubric_text, processing_job_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, runId, submissionId, readingRunId, questionPaperId, selected.provider(),
                selected.modelName(), runType, rubricText, jobId);
        return runId;
    }

    private MarkingOutcome failRunOutcome(
            UUID runId, String rawReply, ReadFailureKind failureKind, String reason) {
        failRun(runId, rawReply, reason);
        return new MarkingOutcome(findRunForMarking(runId), failureKind, reason);
    }

    private MarkingRunView findRunForMarking(UUID runId) {
        List<UUID> submissions = jdbcTemplate.query(
                "SELECT submission_id FROM marking_runs WHERE id = ?",
                (rs, row) -> rs.getObject("submission_id", UUID.class), runId);
        if (submissions.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved marking run not found.");
        return findRun(submissions.getFirst(), runId);
    }

    private MarkingOutcome failed(MarkingRunView run, ReadFailureKind failureKind, String reason) {
        return new MarkingOutcome(run, failureKind, reason);
    }

    public MarkingRunView latestRun(UUID submissionId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM marking_runs WHERE submission_id = ? "
                        + "ORDER BY started_at DESC, id DESC LIMIT 1",
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class),
                submissionId);
        return runIds.isEmpty() ? null : findRun(submissionId, runIds.get(0));
    }

    public List<MarkingRunSummary> listRuns(UUID submissionId) {
        return jdbcTemplate.query(
                "SELECT id, run_type, provider, model_name, started_at, succeeded FROM marking_runs "
                        + "WHERE submission_id = ? ORDER BY started_at DESC, id DESC",
                (resultSet, rowNumber) -> new MarkingRunSummary(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("run_type"),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getTimestamp("started_at").toInstant().toString(),
                        resultSet.getBoolean("succeeded")),
                submissionId);
    }

    public MarkingRunView getRun(UUID submissionId, UUID runId) {
        return findRun(submissionId, runId);
    }

    public List<Answer> answersForRun(UUID submissionId, UUID runId) {
        List<UUID> readingRuns = jdbcTemplate.query("""
                SELECT reading_run_id FROM marking_runs WHERE submission_id = ? AND id = ?
                """, (rs, row) -> rs.getObject("reading_run_id", UUID.class), submissionId, runId);
        if (readingRuns.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved marking run not found.");
        }
        return transcriptionService.getRun(submissionId, readingRuns.getFirst()).answers();
    }

    private List<byte[]> renderQuestionPaper(byte[] pdfBytes) throws IOException {
        List<byte[]> pages = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFRenderer renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);
            for (int pageNumber = 0; pageNumber < document.getNumberOfPages(); pageNumber++) {
                BufferedImage rendered = renderer.renderImageWithDPI(pageNumber, PDF_RENDER_DPI);
                BufferedImage resized = shrinkToLimit(rendered);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                if (!ImageIO.write(resized, "jpeg", output)) {
                    throw new IOException("JPEG encoder is unavailable.");
                }
                pages.add(output.toByteArray());
            }
        }
        if (pages.isEmpty()) {
            throw new IOException("The question paper has no pages.");
        }
        return List.copyOf(pages);
    }

    private record SubmissionExam(UUID id, String name, UUID questionPaperId) {}
    private record PaperSelection(UUID examId, UUID paperId) {}

    private BufferedImage shrinkToLimit(BufferedImage source) {
        double scale = Math.min(1.0, (double) MAX_IMAGE_SIDE / Math.max(source.getWidth(), source.getHeight()));
        if (scale == 1.0) {
            return source;
        }

        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        return resized;
    }

    private String formatAnswers(List<Answer> answers) {
        StringBuilder text = new StringBuilder();
        for (Answer answer : answers) {
            if (!text.isEmpty()) {
                text.append("\n\n");
            }
            text.append("Question number: ").append(answer.q()).append('\n').append(answer.text());
        }
        return text.toString();
    }

    private ParsedMarks parseMarks(String rawReply) {
        try {
            JsonNode root = objectMapper.readTree(rawReply);
            JsonNode marksNode = root.get("marks");
            JsonNode unassignedNode = root.get("unassigned");
            if (marksNode == null || !marksNode.isArray()
                    || unassignedNode == null || !unassignedNode.isArray()) {
                throw new InvalidModelReplyException(
                        "The model reply was not valid JSON with marks and unassigned lists.");
            }

            List<MarkRow> marks = new ArrayList<>();
            for (JsonNode mark : marksNode) {
                JsonNode question = mark.get("q");
                JsonNode maximum = mark.get("max_marks");
                JsonNode awarded = mark.get("marks_awarded");
                JsonNode explanation = mark.get("explanation");
                if (question == null || !question.isTextual()
                        || maximum == null || !maximum.isNumber()
                        || awarded == null || !awarded.isNumber()
                        || explanation == null || !explanation.isTextual()) {
                    throw new InvalidModelReplyException(
                            "The model reply did not match the required marks format. You can try again.");
                }
                BigDecimal maxMarks = new BigDecimal(maximum.asText());
                BigDecimal marksAwarded = new BigDecimal(awarded.asText());
                if (maxMarks.signum() < 0 || marksAwarded.signum() < 0) {
                    throw new InvalidModelReplyException(
                            "The model reply contained an invalid mark value. You can try again.");
                }
                marks.add(new MarkRow(question.asText(), maxMarks, marksAwarded, explanation.asText()));
            }

            List<String> unassigned = new ArrayList<>();
            for (JsonNode answer : unassignedNode) {
                if (!answer.isTextual()) {
                    throw new InvalidModelReplyException(
                            "The model reply did not match the required unassigned answers format. You can try again.");
                }
                unassigned.add(answer.asText());
            }
            return new ParsedMarks(List.copyOf(marks), List.copyOf(unassigned));
        } catch (InvalidModelReplyException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidModelReplyException("The model reply was not valid JSON. You can try again.");
        }
    }

    private String marksJson(List<MarkRow> marks) {
        List<Map<String, Object>> values = marks.stream()
                .map(mark -> Map.<String, Object>of(
                        "q", mark.q(),
                        "max_marks", mark.maxMarks(),
                        "marks_awarded", mark.marksAwarded(),
                        "explanation", mark.explanation()))
                .toList();
        return json(values);
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not save the marking result.", exception);
        }
    }

    private void failRun(UUID runId, String rawReply, String errorMessage) {
        jdbcTemplate.update(
                "UPDATE marking_runs SET succeeded = FALSE, raw_reply = ?, parsed_marks = NULL, "
                        + "unassigned = NULL, error_message = ? WHERE id = ?",
                rawReply,
                errorMessage,
                runId);
    }

    private MarkingRunView findRun(UUID submissionId, UUID runId) {
        List<MarkingRunRecord> runs = jdbcTemplate.query("""
                SELECT run.id, run.provider, run.model_name, run.started_at, run.succeeded,
                       run.run_type, run.rubric_text, run.reading_run_id,
                       run.parsed_marks::text AS parsed_marks_json,
                       run.unassigned::text AS unassigned_json, run.error_message, submission.exam_id
                FROM marking_runs run
                JOIN answer_submissions submission ON submission.id = run.submission_id
                WHERE run.submission_id = ? AND run.id = ?
                """, (rs, row) -> new MarkingRunRecord(
                rs.getObject("id", UUID.class), rs.getString("provider"), rs.getString("model_name"),
                rs.getTimestamp("started_at").toInstant().toString(), rs.getBoolean("succeeded"),
                rs.getString("run_type"), rs.getString("rubric_text"),
                rs.getObject("reading_run_id", UUID.class), rs.getString("parsed_marks_json"),
                rs.getString("unassigned_json"), rs.getString("error_message"),
                rs.getObject("exam_id", UUID.class)), submissionId, runId);
        if (runs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved marking run not found.");
        }
        MarkingRunRecord run = runs.getFirst();
        List<MarkRow> marks = readMarks(run.parsedMarksJson());
        List<String> unassigned = readUnassigned(run.unassignedJson());
        List<Answer> answers = run.readingRunId() == null
                ? List.of() : transcriptionService.getRun(submissionId, run.readingRunId()).answers();
        ChoiceRuleService.MarkingTotal total = choiceRuleService.summarize(
                run.examId(), run.runType(), run.rubricText(), marks, answers);
        return new MarkingRunView(run.id(), run.provider(), run.modelName(), run.startedAt(), run.succeeded(),
                marks, unassigned, run.runType(), run.rubricText(),
                questionsWithoutRubric(run.runType(), run.rubricText(), marks),
                total.awarded(), total.maximum(), total.items(), run.errorMessage());
    }

    private List<String> questionsWithoutRubric(String runType, String rubricText, List<MarkRow> marks) {
        if (!"rubric".equals(runType) || rubricText == null) {
            return List.of();
        }
        Set<String> covered = coveredQuestionNumbers(rubricText);
        Set<String> unscoredByRubric = new LinkedHashSet<>();
        for (MarkRow mark : marks) {
            if (!covered.contains(normalizeQuestionNumber(mark.q()))) {
                unscoredByRubric.add(mark.q());
            }
        }
        return List.copyOf(unscoredByRubric);
    }

    private List<MarkRow> addNoRubricPrefixes(String rubricText, List<MarkRow> marks) {
        Set<String> covered = coveredQuestionNumbers(rubricText);
        return marks.stream()
                .map(mark -> {
                    if (covered.contains(normalizeQuestionNumber(mark.q()))
                            || mark.explanation().stripLeading().toLowerCase(Locale.ROOT).startsWith("no rubric:")) {
                        return mark;
                    }
                    return new MarkRow(
                            mark.q(), mark.maxMarks(), mark.marksAwarded(), "No rubric: " + mark.explanation());
                })
                .toList();
    }

    private Set<String> coveredQuestionNumbers(String rubricText) {
        return rubricService.questionNumbersIn(rubricText).stream()
                .map(this::normalizeQuestionNumber)
                .collect(java.util.stream.Collectors.toSet());
    }

    private String normalizeQuestionNumber(String questionNumber) {
        String normalized = questionNumber.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("Q") ? normalized.substring(1) : normalized;
    }

    private List<MarkRow> readMarks(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            List<MarkRow> marks = new ArrayList<>();
            for (JsonNode mark : root) {
                marks.add(new MarkRow(
                        mark.path("q").asText(),
                        new BigDecimal(mark.path("max_marks").asText()),
                        new BigDecimal(mark.path("marks_awarded").asText()),
                        mark.path("explanation").asText()));
            }
            return List.copyOf(marks);
        } catch (Exception exception) {
            return List.of();
        }
    }

    private List<String> readUnassigned(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            List<String> answers = new ArrayList<>();
            for (JsonNode answer : root) {
                answers.add(answer.asText());
            }
            return List.copyOf(answers);
        } catch (Exception exception) {
            return List.of();
        }
    }

    public record MarkRow(String q, BigDecimal maxMarks, BigDecimal marksAwarded, String explanation) {}

    public enum MarkingMode {
        NO_RUBRIC("no-rubric"),
        RUBRIC("rubric");

        private final String runType;

        MarkingMode(String runType) {
            this.runType = runType;
        }

        public String runType() {
            return runType;
        }
    }

    public record MarkingOutcome(MarkingRunView run, ReadFailureKind failureKind, String failureReason) {}

    public record MarkingRunSummary(
            UUID id,
            String runType,
            String provider,
            String modelName,
            String startedAt,
            boolean succeeded) {}

    public record MarkingRunView(
            UUID id,
            String provider,
            String modelName,
            String startedAt,
            boolean succeeded,
            List<MarkRow> marks,
            List<String> unassigned,
            String runType,
            String rubricText,
            List<String> questionsWithoutRubric,
            BigDecimal totalAwarded,
            BigDecimal totalMaximum,
            List<ChoiceRuleService.ScoredItem> scoredItems,
            String errorMessage) {}

    private record ParsedMarks(List<MarkRow> marks, List<String> unassigned) {}
    private record RubricSnapshot(String text) {}
    private record MarkingRunRecord(
            UUID id, String provider, String modelName, String startedAt, boolean succeeded,
            String runType, String rubricText, UUID readingRunId, String parsedMarksJson,
            String unassignedJson, String errorMessage, UUID examId) {}

    private static class InvalidModelReplyException extends RuntimeException {
        InvalidModelReplyException(String message) {
            super(message);
        }
    }
}

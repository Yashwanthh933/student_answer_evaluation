package com.answerscripts.transcription;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.answerscripts.admin.ModelDefinition;
import com.answerscripts.admin.ModelCredentialException;
import com.answerscripts.admin.ModelCredentialProvider;
import com.answerscripts.storage.FileStorage;
import com.answerscripts.submission.SubmissionReadService;
import com.answerscripts.submission.SubmissionReadService.AdminPage;
import com.answerscripts.submission.SubmissionReadService.AdminSubmissionView;
import com.answerscripts.submission.SubmissionReadService.StoredPage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TranscriptionService {

    private static final int MAX_IMAGE_SIDE = 1600;

    private final JdbcTemplate jdbcTemplate;
    private final SubmissionReadService submissionReadService;
    private final FileStorage fileStorage;
    private final ModelProviderClient modelProviderClient;
    private final ModelCredentialProvider credentialProvider;
    private final ObjectMapper objectMapper;
    private final Path instructionsFile;

    public TranscriptionService(
            JdbcTemplate jdbcTemplate,
            SubmissionReadService submissionReadService,
            FileStorage fileStorage,
            ModelProviderClient modelProviderClient,
            ModelCredentialProvider credentialProvider,
            ObjectMapper objectMapper,
            @Value("${app.transcription.instructions-file}") String instructionsFile) {
        this.jdbcTemplate = jdbcTemplate;
        this.submissionReadService = submissionReadService;
        this.fileStorage = fileStorage;
        this.modelProviderClient = modelProviderClient;
        this.credentialProvider = credentialProvider;
        this.objectMapper = objectMapper;
        this.instructionsFile = Path.of(instructionsFile);
    }

    public List<SubmissionItem> listSubmissions() {
        return submissionReadService.listAll().stream()
                .map(submission -> new SubmissionItem(submission.submissionId(), submission.pageCount()))
                .toList();
    }

    public SubmissionDetail getSubmission(UUID submissionId) {
        List<PageView> pages = submissionReadService.pagesForAdmin(submissionId).stream()
                .map(page -> new PageView(
                        page.pageNumber(),
                        "/api/transcriptions/submissions/" + submissionId
                                + "/pages/" + page.pageNumber() + "/image"))
                .toList();
        List<RunSummary> runs = listRuns(submissionId);
        RunView latestRun = runs.isEmpty() ? null : findRun(submissionId, runs.get(0).id());
        return new SubmissionDetail(submissionId, pages, latestRun, runs);
    }

    public RunView getRun(UUID submissionId, UUID runId) {
        return findRun(submissionId, runId);
    }

    public RunView latestSuccessfulReading(UUID submissionId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM transcription_runs WHERE submission_id = ? AND succeeded = TRUE "
                        + "ORDER BY started_at DESC, id DESC LIMIT 1",
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class),
                submissionId);
        return runIds.isEmpty() ? null : findRun(submissionId, runIds.get(0));
    }

    public PageImage loadPageImage(UUID submissionId, int pageNumber) throws IOException {
        StoredPage page = submissionReadService.findPageForAdmin(submissionId, pageNumber);
        return new PageImage(page.contentType(), fileStorage.load(page.storedFilename()));
    }

    public ReadOutcome readPagesForJob(
            UUID submissionId, UUID processingJobId, long maximumImageBytes, ReadModel readModel) {
        UUID completedRunId = successfulRunForJob(processingJobId);
        if (completedRunId != null) return new ReadOutcome(findRun(completedRunId), null, null);

        List<AdminPage> pages = submissionReadService.pagesForAdmin(submissionId);
        if (pages.isEmpty()) {
            return failed(null, ReadFailureKind.PERMANENT, "This submission has no pages to read.");
        }

        if (readModel == null) return failed(null, ReadFailureKind.PERMANENT, "No AI model chosen.");
        ModelDefinition model = new ModelDefinition("processing", readModel.provider(), readModel.modelName(),
                readModel.endpoint(), readModel.apiKeyEnv(), readModel.canReadImages());

        UUID runId = startRun(submissionId, processingJobId, model);

        String rawReply = null;
        try {
            String apiKey = credentialProvider.resolve(model.apiKeyEnv()).orElse(null);
            if (apiKey == null) {
                return failRunOutcome(runId, null, ReadFailureKind.PERMANENT,
                        "No API key configured for the selected model.");
            }
            if (!model.canReadImages()) {
                return failRunOutcome(runId, null, ReadFailureKind.PERMANENT,
                        "The selected model cannot read images.");
            }

            String instructions = Files.readString(instructionsFile);
            List<byte[]> resizedPages = new ArrayList<>();
            long totalImageBytes = 0;
            for (AdminPage page : pages) {
                byte[] image = toJpeg(page);
                if (image.length > maximumImageBytes - totalImageBytes) {
                    return failRunOutcome(runId, null, ReadFailureKind.PERMANENT,
                            "The pages exceed the configured image size limit for one request.");
                }
                totalImageBytes += image.length;
                resizedPages.add(image);
            }

            rawReply = modelProviderClient.readPages(model, apiKey, instructions, resizedPages);
            List<Answer> answers;
            try {
                answers = parseAnswers(rawReply);
            } catch (InvalidModelReplyException exception) {
                return failRunOutcome(runId, rawReply, ReadFailureKind.RETRYABLE, exception.getMessage());
            }

            String parsedAnswers = objectMapper.writeValueAsString(Map.of("answers", answers));
            jdbcTemplate.update(
                    "UPDATE transcription_runs SET succeeded = TRUE, raw_reply = ?, "
                            + "parsed_answers = ?::jsonb, error_message = NULL WHERE id = ?",
                    rawReply,
                    parsedAnswers,
                    runId);
        } catch (ModelCredentialException exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "The stored provider credential is unavailable. Check MODEL_CREDENTIAL_MASTER_KEY.");
        } catch (ModelProviderClient.ProviderRequestException exception) {
            return failRunOutcome(runId, rawReply, exception.failureKind(), exception.getMessage());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return failRunOutcome(runId, rawReply, ReadFailureKind.RETRYABLE,
                    "The model request was interrupted. You can try again.");
        } catch (IOException exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "Could not prepare the stored pages or read the instructions file.");
        } catch (tools.jackson.core.JacksonException exception) {
            return failRunOutcome(runId, rawReply, ReadFailureKind.PERMANENT,
                    "The transcription could not be saved.");
        }
        return new ReadOutcome(findRun(runId), null, null);
    }

    private ReadOutcome failRunOutcome(UUID runId, String rawReply, ReadFailureKind kind, String reason) {
        failRun(runId, rawReply, reason);
        return failed(findRun(runId), kind, reason);
    }

    private ReadOutcome failed(RunView run, ReadFailureKind kind, String reason) {
        return new ReadOutcome(run, kind, reason);
    }

    private UUID successfulRunForJob(UUID processingJobId) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM transcription_runs WHERE processing_job_id = ? AND succeeded = TRUE",
                (rs, row) -> rs.getObject("id", UUID.class), processingJobId);
        return runIds.isEmpty() ? null : runIds.getFirst();
    }

    private UUID startRun(UUID submissionId, UUID processingJobId, ModelDefinition model) {
        List<UUID> runIds = jdbcTemplate.query(
                "SELECT id FROM transcription_runs WHERE processing_job_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), processingJobId);
        if (!runIds.isEmpty()) {
            UUID runId = runIds.getFirst();
            jdbcTemplate.update("""
                    UPDATE transcription_runs
                    SET provider = ?, model_name = ?, started_at = CURRENT_TIMESTAMP,
                        succeeded = FALSE, raw_reply = NULL, parsed_answers = NULL, error_message = NULL
                    WHERE id = ?
                    """, model.provider(), model.modelName(), runId);
            return runId;
        }
        UUID runId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO transcription_runs (id, submission_id, processing_job_id, provider, model_name)
                VALUES (?, ?, ?, ?, ?)
                """, runId, submissionId, processingJobId, model.provider(), model.modelName());
        return runId;
    }

    private byte[] toJpeg(AdminPage page) throws IOException {
        StoredPage storedPage = new StoredPage(page.storedFilename(), page.contentType());
        BufferedImage source;
        try (var input = fileStorage.load(storedPage.storedFilename()).getInputStream()) {
            source = ImageIO.read(input);
        }
        if (source == null) {
            throw new IOException("Stored page is not a supported image.");
        }

        double scale = Math.min(1.0, (double) MAX_IMAGE_SIDE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage jpeg = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = jpeg.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!ImageIO.write(jpeg, "jpeg", output)) {
            throw new IOException("JPEG encoder is unavailable.");
        }
        return output.toByteArray();
    }

    private List<Answer> parseAnswers(String rawReply) {
        try {
            JsonNode root = objectMapper.readTree(rawReply);
            JsonNode answersNode = root.get("answers");
            if (answersNode == null || !answersNode.isArray()) {
                throw new InvalidModelReplyException("The model reply was not valid JSON with an answers list.");
            }

            List<Answer> answers = new ArrayList<>();
            for (JsonNode answer : answersNode) {
                JsonNode question = answer.get("q");
                JsonNode text = answer.get("text");
                if (question == null || !question.isTextual() || text == null || !text.isTextual()) {
                    throw new InvalidModelReplyException(
                            "The model reply did not match the required answers format. You can try again.");
                }
                answers.add(new Answer(question.asText(), text.asText()));
            }
            return List.copyOf(answers);
        } catch (InvalidModelReplyException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new InvalidModelReplyException("The model reply was not valid JSON. You can try again.");
        }
    }

    private void failRun(UUID runId, String rawReply, String errorMessage) {
        jdbcTemplate.update(
                "UPDATE transcription_runs SET succeeded = FALSE, raw_reply = ?, "
                        + "parsed_answers = NULL, error_message = ? WHERE id = ?",
                rawReply,
                errorMessage,
                runId);
    }

    private List<RunSummary> listRuns(UUID submissionId) {
        return jdbcTemplate.query(
                "SELECT id, provider, model_name, started_at, succeeded FROM transcription_runs "
                        + "WHERE submission_id = ? ORDER BY started_at DESC, id DESC",
                (resultSet, rowNumber) -> new RunSummary(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getTimestamp("started_at").toInstant().toString(),
                        resultSet.getBoolean("succeeded")),
                submissionId);
    }

    private RunView findRun(UUID submissionId, UUID runId) {
        List<RunView> runs = jdbcTemplate.query(
                "SELECT id, provider, model_name, started_at, succeeded, parsed_answers::text AS parsed_json, "
                        + "error_message FROM transcription_runs WHERE submission_id = ? AND id = ?",
                (resultSet, rowNumber) -> new RunView(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getTimestamp("started_at").toInstant().toString(),
                        resultSet.getBoolean("succeeded"),
                        readStoredAnswers(resultSet.getString("parsed_json")),
                        resultSet.getString("error_message")),
                submissionId,
                runId);
        if (runs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved reading run not found.");
        }
        return runs.get(0);
    }

    private RunView findRun(UUID runId) {
        List<RunView> runs = jdbcTemplate.query(
                "SELECT id, submission_id, provider, model_name, started_at, succeeded, "
                        + "parsed_answers::text AS parsed_json, error_message "
                        + "FROM transcription_runs WHERE id = ?",
                (resultSet, rowNumber) -> new RunView(
                        resultSet.getObject("id", UUID.class),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getTimestamp("started_at").toInstant().toString(),
                        resultSet.getBoolean("succeeded"),
                        readStoredAnswers(resultSet.getString("parsed_json")),
                        resultSet.getString("error_message")),
                runId);
        if (runs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved reading run not found.");
        }
        return runs.get(0);
    }

    private List<Answer> readStoredAnswers(String json) {
        if (json == null) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            List<Answer> answers = new ArrayList<>();
            for (JsonNode answer : root.path("answers")) {
                answers.add(new Answer(answer.path("q").asText(), answer.path("text").asText()));
            }
            return List.copyOf(answers);
        } catch (Exception exception) {
            return List.of();
        }
    }

    public record SubmissionItem(UUID submissionId, int pageCount) {}

    public record PageView(int pageNumber, String imageUrl) {}

    public record SubmissionDetail(
            UUID submissionId,
            List<PageView> pages,
            RunView latestRun,
            List<RunSummary> runs) {}

    public record RunSummary(
            UUID id,
            String provider,
            String modelName,
            String startedAt,
            boolean succeeded) {}

    public record Answer(String q, String text) {}

    public record RunView(
            UUID id,
            String provider,
            String modelName,
            String startedAt,
            boolean succeeded,
            List<Answer> answers,
            String errorMessage) {}

    public record ReadOutcome(RunView run, ReadFailureKind failureKind, String failureReason) {}

    public record ReadModel(String provider, String modelName, String endpoint, String apiKeyEnv,
            boolean canReadImages) {}

    public record PageImage(String contentType, Resource resource) {}

    private static class InvalidModelReplyException extends RuntimeException {
        InvalidModelReplyException(String message) {
            super(message);
        }
    }
}

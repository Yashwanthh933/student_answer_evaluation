package com.answerscripts.submission;

import java.util.List;
import java.util.UUID;

import com.answerscripts.storage.FileStorage;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/submission-browser")
@Tag(name = "Submission browsing", description = "Search and browse submitted answer scripts")
public class SubmissionBrowseController {

    private final SubmissionBrowseService browseService;
    private final SubmissionReadService submissionReadService;
    private final FileStorage fileStorage;

    public SubmissionBrowseController(
            SubmissionBrowseService browseService,
            SubmissionReadService submissionReadService,
            FileStorage fileStorage) {
        this.browseService = browseService;
        this.submissionReadService = submissionReadService;
        this.fileStorage = fileStorage;
    }

    @GetMapping("/submissions")
    @Operation(summary = "Browse submissions", description = "Returns one server-paginated page of submissions matching the supplied filters.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "A page of matching submissions is returned.",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = SubmissionListResponse.class))),
        @ApiResponse(responseCode = "400", description = "The requested page or page size is invalid."),
        @ApiResponse(responseCode = "401", description = "Authentication is required."),
        @ApiResponse(responseCode = "403", description = "The account cannot browse submissions.")
    })
    SubmissionListResponse submissions(
            @RequestParam(required = false) UUID examId,
            @RequestParam(required = false) String subject,
            @RequestParam(required = false) String branch,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer semester,
            @RequestParam(required = false) String section,
            @RequestParam(required = false) String rollNumberPrefix,
            @RequestParam(required = false) String identityStatus,
            @Parameter(description = "Zero-based page number", example = "0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size from 1 to 200", example = "50")
            @RequestParam(defaultValue = "50") int size,
            Authentication authentication) {
        String scannerUsername = scannerUsername(authentication);
        boolean examController = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_EXAM_CONTROLLER"::equals);
        SubmissionBrowseService.SubmissionPage result = browseService.listPage(
                scannerUsername, examId, subject, branch, year, semester,
                section, rollNumberPrefix, identityStatus, page, size);
        List<?> submissions = result.submissions().stream()
                        .map(item -> scannerUsername == null ? item : item.forScanner())
                        .toList();
        return new SubmissionListResponse(scannerUsername != null, examController,
                submissions, result.page(), result.size(), result.hasNext());
    }

    @GetMapping("/filters")
    SubmissionBrowseService.FilterOptions filters(Authentication authentication) {
        return browseService.filterOptions(scannerUsername(authentication));
    }

    @GetMapping("/browse")
    BrowseResponse browse(Authentication authentication) {
        String scannerUsername = scannerUsername(authentication);
        List<SubmissionBrowseService.BrowseExamGroup> groups = browseService.browse(scannerUsername);
        return new BrowseResponse(scannerUsername != null, groups);
    }

    @GetMapping("/submissions/{submissionId}/pages")
    List<PageResponse> pages(@PathVariable UUID submissionId, Authentication authentication) {
        return browseService.pages(submissionId, scannerUsername(authentication)).stream()
                .map(page -> new PageResponse(
                        page.pageNumber(), "/api/submission-browser/submissions/" + submissionId
                                + "/pages/" + page.pageNumber() + "/image"))
                .toList();
    }

    @GetMapping("/submissions/{submissionId}/pages/{pageNumber}/image")
    ResponseEntity<Resource> pageImage(
            @PathVariable UUID submissionId,
            @PathVariable int pageNumber,
            Authentication authentication) {
        String scannerUsername = scannerUsername(authentication);
        try {
            SubmissionReadService.StoredPage page = scannerUsername == null
                    ? submissionReadService.findPageForAdmin(submissionId, pageNumber)
                    : submissionReadService.findPage(submissionId, pageNumber, scannerUsername);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(page.contentType()))
                    .body(fileStorage.load(page.storedFilename()));
        } catch (NoSuchFileException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored page image not found.", exception);
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the stored page image.", exception);
        }
    }

    private static String scannerUsername(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_SCANNER"::equals) ? authentication.getName() : null;
    }

    public record SubmissionListResponse(
            boolean scanner, boolean examController,
            List<?> submissions, int page, int size, boolean hasNext) {}

    public record PageResponse(int pageNumber, String imageUrl) {}

    public record BrowseResponse(
            boolean scanner, List<SubmissionBrowseService.BrowseExamGroup> groups) {}
}

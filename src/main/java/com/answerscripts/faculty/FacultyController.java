package com.answerscripts.faculty;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/faculty")
@Tag(name = "Faculty", description = "Branch-scoped faculty profile management")
public class FacultyController {

    private final FacultyService facultyService;

    public FacultyController(FacultyService facultyService) {
        this.facultyService = facultyService;
    }

    @GetMapping
    List<FacultyService.FacultyView> list(Authentication authentication) {
        return facultyService.list(authentication.getName());
    }

    @PostMapping(path = "/imports", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Import faculty from CSV", description = "Imports faculty profiles into the signed-in controller's branch.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Import results and one-time credentials returned.",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = FacultyService.FacultyImportResult.class))),
        @ApiResponse(responseCode = "400", description = "The CSV file or its rows are invalid."),
        @ApiResponse(responseCode = "403", description = "The account is not allowed to import faculty."),
        @ApiResponse(responseCode = "429", description = "The import rate limit has been exceeded.")
    })
    FacultyService.FacultyImportResult importCsv(
            Authentication authentication, @RequestParam("file") MultipartFile file) {
        return facultyService.importCsv(authentication.getName(), file);
    }
}

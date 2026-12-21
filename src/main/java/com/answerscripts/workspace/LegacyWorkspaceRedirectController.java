package com.answerscripts.workspace;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LegacyWorkspaceRedirectController {

    @GetMapping({"/exams.html", "/students.html", "/question-paper.html", "/rubric.html",
            "/browse.html", "/branch-submissions.html", "/processing.html", "/roll-call.html",
            "/upload.html", "/confirm-student.html", "/my-reviews.html", "/my-review.html",
            "/settings.html", "/users.html", "/faculty.html", "/transcription.html", "/change-password.html"})
    public ResponseEntity<Void> redirect(HttpServletRequest request,
                                         @RequestParam MultiValueMap<String, String> parameters,
                                         Authentication authentication) {
        String path = request.getRequestURI();
        String page = path.substring(path.lastIndexOf('/') + 1, path.length() - ".html".length());
        String role = authentication == null ? "" : authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority().replaceFirst("^ROLE_", ""))
                .findFirst().orElse("");
        return ResponseEntity.status(HttpStatus.FOUND).location(destination(page, parameters, role)).build();
    }

    URI destination(String page, Map<String, List<String>> parameters) {
        return destination(page, parameters, "EXAM_CONTROLLER");
    }

    URI destination(String page, Map<String, List<String>> parameters, String role) {
        if (page.equals("change-password")) return URI.create("/app/#/change-password");
        String workspace = switch (page) {
            case "exams" -> "exams";
            case "students" -> "students";
            case "question-paper" -> "question-papers";
            case "rubric" -> "rubrics";
            case "browse" -> "browse";
            case "branch-submissions" -> "branch-submissions";
            case "processing" -> "processing";
            case "roll-call" -> "roll-call";
            case "upload", "confirm-student" -> "new-submission";
            case "my-reviews", "my-review" -> "my-reviews";
            case "settings" -> "system";
            case "users" -> "users";
            case "faculty" -> "faculty";
            case "transcription" -> role.equals("SUPER_ADMIN") ? "saved-results" : "read-mark";
            default -> throw new IllegalArgumentException("Unknown workspace page");
        };
        if (page.equals("confirm-student") || page.equals("my-review")) {
            String id = first(parameters, "submissionId");
            if (id != null) {
                try {
                    workspace += "/" + UUID.fromString(id);
                } catch (IllegalArgumentException ignored) {
                    // The workspace opens its list when the old link has no valid submission ID.
                }
            }
        }
        List<String> fields = switch (page) {
            case "students" -> List.of("branch", "year", "regulation", "search");
            case "question-paper", "rubric" -> List.of("exam");
            case "processing" -> List.of("status", "type", "examId", "page");
            case "roll-call" -> List.of("examId", "studentId", "page");
            default -> List.of();
        };
        StringJoiner query = new StringJoiner("&");
        for (String field : fields) {
            String value = first(parameters, field);
            if (value != null && !value.isBlank()) {
                query.add(field + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8));
            }
        }
        return URI.create("/app/#/workspace/" + workspace + (query.length() == 0 ? "" : "?" + query));
    }

    private String first(Map<String, List<String>> parameters, String field) {
        List<String> values = parameters.get(field);
        return values == null || values.isEmpty() ? null : values.getFirst();
    }
}

package com.answerscripts.student;

import java.security.Principal;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class StudentConfirmationPageController {

    private final StudentConfirmationService confirmationService;

    public StudentConfirmationPageController(StudentConfirmationService confirmationService) {
        this.confirmationService = confirmationService;
    }

    @GetMapping(value = "/confirm-student.html", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Resource> page(@RequestParam UUID submissionId, Principal principal) {
        confirmationService.page(submissionId, principal.getName());
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML)
                .body(new ClassPathResource("static/confirm-student.html"));
    }
}

package com.answerscripts.exam;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/roll-call/exams")
@Validated
public class RollCallController {

    private final RollCallService service;

    public RollCallController(RollCallService service) {
        this.service = service;
    }

    @GetMapping("/{examId}")
    RollCallService.RollCallView rollCall(
            @PathVariable UUID examId, @RequestParam(defaultValue = "0") @Min(0) int page) {
        return service.rollCall(examId, page);
    }

    @GetMapping("/{examId}/students/{studentId}")
    RollCallService.StudentView student(@PathVariable UUID examId, @PathVariable UUID studentId) {
        return service.studentForExam(examId, studentId);
    }
}

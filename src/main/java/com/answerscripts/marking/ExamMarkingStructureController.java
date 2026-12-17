package com.answerscripts.marking;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/exams")
public class ExamMarkingStructureController {

    private final ChoiceRuleService choiceRuleService;

    public ExamMarkingStructureController(ChoiceRuleService choiceRuleService) {
        this.choiceRuleService = choiceRuleService;
    }

    @PutMapping("/{examId}/choice-rules")
    ChoiceRuleService.ExamMarkingStructure saveRules(
            @PathVariable UUID examId,
            @RequestBody SaveChoiceRulesRequest request,
            Authentication authentication) {
        return choiceRuleService.saveRules(examId, request.rulesText(), authentication.getName());
    }

    public record SaveChoiceRulesRequest(String rulesText) {}
}

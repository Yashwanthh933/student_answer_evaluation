package com.answerscripts.marking;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.answerscripts.auth.BranchScopeService;
import com.answerscripts.rubric.RubricService;
import com.answerscripts.rubric.RubricService.RubricAnalysis;
import com.answerscripts.rubric.RubricService.RubricUnit;
import com.answerscripts.transcription.TranscriptionService.Answer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChoiceRuleService {

    private static final Pattern RULE_LINE = Pattern.compile("^(.+?):\\s*(best|first)\\s+([0-9]+)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ITEM_LABEL = Pattern.compile(
            "^Q?(\\d+)([A-Za-z])?(?:\\(([A-Za-z0-9]+)\\))?$", Pattern.CASE_INSENSITIVE);

    private final ChoiceRuleRepository repository;
    private final RubricService rubricService;
    private final BranchScopeService branchScopeService;

    public ChoiceRuleService(
            ChoiceRuleRepository repository, RubricService rubricService, BranchScopeService branchScopeService) {
        this.repository = repository;
        this.rubricService = rubricService;
        this.branchScopeService = branchScopeService;
    }

    public List<ExamMarkingStructure> listExamStructures() {
        return repository.listExamRules().stream().map(this::view).toList();
    }

    public ExamMarkingStructure examStructure(UUID examId) {
        ChoiceRuleRepository.ExamRuleRow exam = repository.examRules(examId);
        if (exam == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");
        return view(exam);
    }

    @Transactional
    public ExamMarkingStructure saveRules(UUID examId, String rulesText, String username) {
        branchScopeService.requireExamAccess(username, examId);
        if (rulesText == null) {
            throw badRequest("Choice rules are required. Leave the text empty to clear all rules.");
        }
        ChoiceRuleRepository.ExamRuleRow exam = repository.examRules(examId);
        if (exam == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Exam not found.");

        List<RubricUnit> units = rubricService.analyzeRubric(exam.rubricText()).units();
        analyzeRules(rulesText, units);

        UUID actorId = repository.enabledUserId(username);
        if (actorId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your account is unavailable.");
        }
        repository.save(examId, rulesText, actorId);
        return view(repository.examRules(examId));
    }

    public MarkingTotal summarize(
            UUID examId, String runType, String rubricText, List<MarkingService.MarkRow> marks,
            List<Answer> answers) {
        if (!"rubric".equals(runType) || rubricText == null || rubricText.isBlank()) {
            return summarizeWithoutStructure(marks, answers);
        }
        List<RubricUnit> units = rubricService.analyzeRubric(rubricText).units();
        List<ChoiceRule> rules = analyzeRules(repository.rulesText(examId), units).rules();
        return summarize(units, rules, marks, answers);
    }

    public boolean labelCovers(String parentLabel, String childLabel) {
        return covers(parseLabel(parentLabel), parseLabel(childLabel));
    }

    public boolean sameLabel(String firstLabel, String secondLabel) {
        return normalize(firstLabel).equals(normalize(secondLabel));
    }

    public boolean questionCounts(String questionLabel, List<ScoredItem> items) {
        return items.stream().anyMatch(item -> item.counted() && labelCovers(item.label(), questionLabel));
    }

    private ExamMarkingStructure view(ChoiceRuleRepository.ExamRuleRow row) {
        RubricAnalysis analysis = rubricService.analyzeRubric(row.rubricText());
        String rulesText = row.rulesText() == null ? "" : row.rulesText();
        RuleAnalysis ruleAnalysis = analyzeRules(rulesText, analysis.units());
        return new ExamMarkingStructure(row.examId(), row.examName(),
                row.rubricText() != null && !row.rubricText().isBlank(), analysis.units(),
                rulesText, analysis.warnings(), ruleAnalysis.warnings());
    }

    private static RuleAnalysis analyzeRules(String text, List<RubricUnit> units) {
        if (text == null || text.isBlank()) return new RuleAnalysis(List.of(), List.of());

        List<ChoiceRule> rules = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, Integer> usedItems = new HashMap<>();
        Map<String, Integer> coveredUnits = new HashMap<>();
        String[] lines = text.split("\\R", -1);

        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (line.isEmpty()) continue;
            Matcher matcher = RULE_LINE.matcher(line);
            if (!matcher.matches()) {
                throw badRequest("Line " + (index + 1)
                        + " must use '<items>: best <N>' or '<items>: first <N>'.");
            }

            List<ChoiceItem> items = new ArrayList<>();
            String[] rawItems = matcher.group(1).split(",", -1);
            for (String rawItem : rawItems) {
                String displayLabel = rawItem.trim();
                Matcher labelMatcher = ITEM_LABEL.matcher(displayLabel);
                if (!labelMatcher.matches()) {
                    throw badRequest("Line " + (index + 1) + " contains an invalid item label: " + displayLabel);
                }
                ChoiceItem item = new ChoiceItem("Q" + labelMatcher.group(1)
                        + nullToEmpty(labelMatcher.group(2)) + formatPart(labelMatcher.group(3)),
                        labelMatcher.group(1), labelMatcher.group(2), labelMatcher.group(3), items.size());
                items.add(item);

                String itemKey = normalize(item.label());
                Integer priorRule = usedItems.putIfAbsent(itemKey, rules.size());
                if (priorRule != null) {
                    warnings.add(priorRule == rules.size()
                            ? item.label() + " is listed more than once in a choice rule."
                            : item.label() + " is used in more than one choice rule.");
                }

                List<RubricUnit> matches = units.stream()
                        .filter(unit -> covers(item, parseLabel(unit.label())))
                        .toList();
                if (matches.isEmpty()) {
                    warnings.add(item.label() + " does not match any rubric unit.");
                } else {
                    for (RubricUnit unit : matches) {
                        Integer previous = coveredUnits.putIfAbsent(normalize(unit.label()), rules.size());
                        if (previous != null) {
                            warnings.add(previous == rules.size()
                                    ? unit.label() + " is covered by more than one item in a choice rule."
                                    : unit.label() + " is covered by more than one choice rule.");
                        }
                    }
                }
            }

            int count;
            try {
                count = Integer.parseInt(matcher.group(3));
            } catch (NumberFormatException exception) {
                throw badRequest("Line " + (index + 1) + " has an invalid item count.");
            }
            if (count < 1) throw badRequest("Line " + (index + 1) + " must select at least one item.");
            if (count > items.size()) {
                warnings.add("Line " + (index + 1) + " selects " + count
                        + " items, but lists only " + items.size() + ".");
            }
            ChoicePolicy policy = "best".equalsIgnoreCase(matcher.group(2))
                    ? ChoicePolicy.BEST : ChoicePolicy.FIRST;
            rules.add(new ChoiceRule(policy, count, List.copyOf(items), rules.size()));
        }
        return new RuleAnalysis(List.copyOf(rules), List.copyOf(new LinkedHashSet<>(warnings)));
    }

    private static MarkingTotal summarize(
            List<RubricUnit> units, List<ChoiceRule> rules, List<MarkingService.MarkRow> marks,
            List<Answer> answers) {
        Map<String, BigDecimal> awardedByLabel = new HashMap<>();
        for (MarkingService.MarkRow mark : marks) {
            awardedByLabel.putIfAbsent(normalize(mark.q()), mark.marksAwarded());
        }

        Set<String> assignedUnits = new HashSet<>();
        List<RuleItemScore> ruleItems = new ArrayList<>();
        for (ChoiceRule rule : rules) {
            for (ChoiceItem item : rule.items()) {
                List<RubricUnit> matchingUnits = units.stream()
                        .filter(unit -> covers(item, parseLabel(unit.label())))
                        .toList();
                List<RubricUnit> assigned = matchingUnits.stream()
                        .filter(unit -> assignedUnits.add(normalize(unit.label())))
                        .toList();
                BigDecimal maximum = sumMaximum(assigned);
                BigDecimal awarded = sumAwarded(assigned, awardedByLabel);
                int paperOrder = units.indexOf(matchingUnits.isEmpty() ? null : matchingUnits.getFirst());
                boolean attempted = hasAnswer(item, answers);
                ruleItems.add(new RuleItemScore(item.label(), maximum, awarded, attempted, paperOrder,
                        rule.policy(), rule.count(), rule.order(), item.order()));
            }
        }

        BigDecimal totalAwarded = BigDecimal.ZERO;
        BigDecimal totalMaximum = BigDecimal.ZERO;
        List<ScoredItem> itemSummaries = new ArrayList<>();
        int currentRule = -1;
        List<RuleItemScore> currentItems = new ArrayList<>();
        for (RuleItemScore item : ruleItems) {
            if (currentRule != -1 && currentRule != item.ruleOrder()) {
                RuleTotals totals = countRule(currentItems);
                totalAwarded = totalAwarded.add(totals.awarded());
                totalMaximum = totalMaximum.add(totals.maximum());
                itemSummaries.addAll(totals.items());
                currentItems.clear();
            }
            currentRule = item.ruleOrder();
            currentItems.add(item);
        }
        if (!currentItems.isEmpty()) {
            RuleTotals totals = countRule(currentItems);
            totalAwarded = totalAwarded.add(totals.awarded());
            totalMaximum = totalMaximum.add(totals.maximum());
            itemSummaries.addAll(totals.items());
        }

        for (RubricUnit unit : units) {
            if (assignedUnits.contains(normalize(unit.label()))) continue;
            BigDecimal awarded = awardedByLabel.getOrDefault(normalize(unit.label()), BigDecimal.ZERO);
            totalAwarded = totalAwarded.add(awarded);
            totalMaximum = totalMaximum.add(unit.maximumMarks());
            itemSummaries.add(new ScoredItem(unit.label(), awarded, unit.maximumMarks(),
                    hasAnswer(unit.label(), answers), true));
        }
        return new MarkingTotal(totalAwarded, totalMaximum, List.copyOf(itemSummaries), !assignedUnits.isEmpty());
    }

    private static RuleTotals countRule(List<RuleItemScore> items) {
        if (items.isEmpty()) return new RuleTotals(BigDecimal.ZERO, BigDecimal.ZERO, List.of());
        RuleItemScore first = items.getFirst();
        int count = Math.min(first.count(), items.size());
        List<RuleItemScore> maximumItems = items.stream()
                .sorted(Comparator.comparing(RuleItemScore::maximum).reversed()
                        .thenComparingInt(RuleItemScore::paperOrder)
                        .thenComparingInt(RuleItemScore::itemOrder))
                .limit(count)
                .toList();
        BigDecimal maximum = maximumItems.stream().map(RuleItemScore::maximum)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Comparator<RuleItemScore> paperOrder = Comparator.comparingInt(RuleItemScore::paperOrder)
                .thenComparingInt(RuleItemScore::itemOrder);
        List<RuleItemScore> attempted = items.stream().filter(RuleItemScore::attempted).toList();
        List<RuleItemScore> counted = first.policy() == ChoicePolicy.BEST
                ? attempted.stream().sorted(Comparator.comparing(RuleItemScore::awarded).reversed()
                        .thenComparing(paperOrder)).limit(count).toList()
                : attempted.stream().sorted(paperOrder).limit(count).toList();
        Set<String> countedKeys = counted.stream().map(RuleItemScore::key).collect(java.util.stream.Collectors.toSet());
        BigDecimal awarded = counted.stream().map(RuleItemScore::awarded).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<ScoredItem> resultItems = items.stream()
                .map(item -> new ScoredItem(item.label(), item.awarded(), item.maximum(), item.attempted(),
                        countedKeys.contains(item.key())))
                .toList();
        return new RuleTotals(awarded, maximum, resultItems);
    }

    private static MarkingTotal summarizeWithoutStructure(
            List<MarkingService.MarkRow> marks, List<Answer> answers) {
        BigDecimal awarded = BigDecimal.ZERO;
        BigDecimal maximum = BigDecimal.ZERO;
        List<ScoredItem> items = new ArrayList<>();
        for (MarkingService.MarkRow mark : marks) {
            awarded = awarded.add(mark.marksAwarded());
            maximum = maximum.add(mark.maxMarks());
            items.add(new ScoredItem(mark.q(), mark.marksAwarded(), mark.maxMarks(),
                    hasAnswer(mark.q(), answers), true));
        }
        return new MarkingTotal(awarded, maximum, List.copyOf(items), false);
    }

    private static BigDecimal sumMaximum(List<RubricUnit> units) {
        return units.stream().map(RubricUnit::maximumMarks).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sumAwarded(List<RubricUnit> units, Map<String, BigDecimal> awardedByLabel) {
        return units.stream().map(unit -> awardedByLabel.getOrDefault(normalize(unit.label()), BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean hasAnswer(ChoiceItem item, List<Answer> answers) {
        return answers.stream().anyMatch(answer -> answer.text() != null && !answer.text().isBlank()
                && covers(item, parseLabel(answer.q())));
    }

    private static boolean hasAnswer(String label, List<Answer> answers) {
        ChoiceItem item = toChoiceItem(label);
        return hasAnswer(item, answers);
    }

    private static ChoiceItem toChoiceItem(String label) {
        Label parsed = parseLabel(label);
        return new ChoiceItem(label, parsed.number(), parsed.alternative(), parsed.part(), 0);
    }

    private static boolean covers(ChoiceItem parent, Label child) {
        return covers(new Label(parent.number(), parent.alternative(), parent.part()), child);
    }

    private static boolean covers(Label parent, Label child) {
        if (!parent.number().equals(child.number())) return false;
        if (parent.alternative() == null) return true;
        if (!parent.alternative().equalsIgnoreCase(child.alternative())) return false;
        return parent.part() == null || parent.part().equalsIgnoreCase(child.part());
    }

    private static Label parseLabel(String label) {
        Matcher matcher = ITEM_LABEL.matcher(label.trim());
        if (!matcher.matches()) return new Label(normalize(label), null, null);
        return new Label(matcher.group(1), matcher.group(2), matcher.group(3));
    }

    private static String normalize(String label) {
        String normalized = label.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("Q") ? normalized.substring(1) : normalized;
    }

    private static String formatPart(String part) {
        return part == null ? "" : "(" + part + ")";
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private enum ChoicePolicy { BEST, FIRST }

    public record ExamMarkingStructure(
            UUID examId, String examName, boolean rubricSaved, List<RubricUnit> units,
            String choiceRulesText, List<String> rubricWarnings, List<String> choiceRuleWarnings) {}

    public record MarkingTotal(
            BigDecimal awarded, BigDecimal maximum, List<ScoredItem> items, boolean choiceRulesApplied) {}

    public record ScoredItem(
            String label, BigDecimal awarded, BigDecimal maximum, boolean attempted, boolean counted) {}

    private record ChoiceRule(ChoicePolicy policy, int count, List<ChoiceItem> items, int order) {}

    private record ChoiceItem(
            String label, String number, String alternative, String part, int order) {}

    private record Label(String number, String alternative, String part) {}

    private record RuleAnalysis(List<ChoiceRule> rules, List<String> warnings) {}

    private record RuleItemScore(
            String label, BigDecimal maximum, BigDecimal awarded, boolean attempted, int paperOrder,
            ChoicePolicy policy, int count, int ruleOrder, int itemOrder) {
        String key() { return ruleOrder + ":" + itemOrder; }
    }

    private record RuleTotals(BigDecimal awarded, BigDecimal maximum, List<ScoredItem> items) {}
}

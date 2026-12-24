# Phase 39: Exam structure and choice rules

## Run

Set up PostgreSQL and the app environment as described in [README](../../README.md). Run the tests:

~~~sh
mvn test
~~~

Start the app with `mvn spring-boot:run`, sign in as the Exam Controller or a Branch Examination Controller, and open **Exams**. Marking runs in the manual checks below need a selected image-capable model and its API key in the app environment.

## Check

Use the existing Rubrics page to save the test rubric for each exam. The Exams page should show each rubric header and maximum, or **No rubric is saved for this exam**. Choice rules use one line per rule, for example `Q2, Q3, Q4, Q5, Q6: best 3`. Branch Examination Controllers can edit rules only for exams in their assigned branch; a save for another branch's exam returns 404.

1. **Mid exam:** Create six compulsory 1-mark units and five 6-mark units `Q2`–`Q6`. Save `Q2, Q3, Q4, Q5, Q6: best 3`. Mark a script that answered all five; the result should count its best three and show **Total 24 out of 24** at maximum.
2. **End-semester:** Create ten compulsory 1-mark units and 12-mark alternatives `Q11a`/`Q11b` through `Q15a`/`Q15b`. Add a `best 1` rule for each pair. The maximum should be 70. A script answering both Q11 alternatives counts the higher one; a script answering neither gets 0 for Q11.
3. **Sub-parts:** Use `Q11a(i) (6 marks)` and `Q11a(ii) (6 marks)` as the units for item 11a, and a 12-mark Q11b alternative. Rule `Q11a, Q11b: best 1` should show 11a as a 12-mark item and sum its two sub-part marks when it counts.
4. **R25 sample:** Save `Q2, Q3, Q4, Q5, Q6, Q7: best 4`. Confirm the maximum total is 50 and the best four attempted items count.
5. Change a rule from `best` to `first`. The result should count the first N attempted items in rubric order.
6. Leave one compulsory unit out of the marking result. It should contribute 0 while its maximum remains in the total. Save a rule containing an unmatched label; the page should show a warning and keep the rule text.
7. Save `Q1: best 1` when units Q1, Q10 and Q11 exist. Q10 and Q11 should stay outside that rule and remain compulsory.

The result page should show each item as counted or not counted and a computed **Total X out of Y**. Choice-rule warnings for unknown items, overlapping items, and an N larger than the number of items do not block saving.

## Boundaries

- This phase adds rubric-derived marking units, per-exam choice rules, total calculations, and result breakdowns.
- It does not add faculty assignment or the faculty review screen, mark changes, approval, roll call, or export.

## Principles

- Applied: rubric units are parsed by `RubricService`; the choice-rule service owns rule validation and total calculation; the repository stores rules with actor and timestamps; PostgreSQL owns the one-row-per-exam constraint; controllers return DTO records; both controller roles can use the endpoint, and the service enforces branch scope for Branch Examination Controllers.
- Deviation: overlapping rubric-unit coverage is warned and the first rule item in text order owns the overlapping unit, so a warned rule set still produces a deterministic total. Malformed lines and non-positive N values are rejected because they cannot be evaluated consistently. Errors use the existing `ResponseStatusException` handling used by neighboring services; this phase did not introduce a separate exception handler.

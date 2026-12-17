# Phase 43: Export final marks

## Run

Start PostgreSQL and run the app using the [README](../../README.md) setup. The test suite applies Flyway migrations in a temporary PostgreSQL schema and drops that schema afterward.

```sh
brew services start postgresql@18
mvn test
```

## Check

1. As an Exam Controller, open `/exams.html`. Finalize three submissions for an exam. The export panel reports finalized, unlinked finalized, and not-yet-finalized counts. Download the CSV and check it has three student rows with the expected totals and rubric questions in order.
2. Finalize another submission without linking it to a student. The page reports it as excluded, and its row is absent from the CSV.

The PostgreSQL-backed export test checks the column order, quoted names, totals, not-counted labels, and exclusion of an unlinked finalized submission.

## Boundaries

- Only finalized submissions linked to a student are exported. The page reports the finalized submissions left out for having no student and submissions not yet finalized.
- The Exam Controller can download the CSV. Other roles cannot use the exam export endpoints.
- If finalized submissions have different saved rubric versions, columns use the first finalized rubric structure and append labels first appearing in later saved structures.

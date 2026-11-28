# Phase 31: Access review

## Run

No database or provider API key is needed for the automated checks. From the project directory, run:

```sh
mvn test
```

The tests use MVC security slices with mocked services and inspect the exact payload maps used for model requests. No external network is contacted.

## Check

1. Run the tests. They verify that only the Exam Controller can list/import students or correct a student link; a Scanner sees confirmation details only for their own submission; and another Scanner cannot open the confirmation page or its student details.
2. For a manual role check, log in separately as Scanner, Super Admin, and Exam Controller. The Scanner and Super Admin should be refused at the student-list page and on a direct correction POST. A Scanner should only be able to open their own confirmation page. The Exam Controller can list/import students and change a link.
3. The model-payload test checks the request body built for OpenAI, Google, and Anthropic. It contains the reading instructions and page image data, with no student-directory data. It does not contact any provider.

## Boundaries

- This is an access review only; it adds no new user-facing behavior.
- Optional Phase 28 remains deferred until Phase 27 has been used on real scripts. The student list is not included in requests to an AI model.

# Phase 1: Stability and security checks

## Run

```sh
mvn -q -Dtest=SubmissionBrowseServiceTest,SubmissionProcessingVisibilityTest,ImageUploadServiceTest,QuestionPaperUploadServiceTest,ExamFinalMarksExportServiceTest test
cd frontend
npm test
npm run build
```

## Check

1. Open [http://localhost:8080/](http://localhost:8080/) in a browser. The health page should show `UP` for both **Application** and **PostgreSQL**. The raw health response is at [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health).
2. Open submission browsing with no query parameters. The response includes `page: 0`, `size: 50`, and `hasNext`; use `?page=1&size=25` to request a later page. `size=201` and a negative page must return HTTP 400.
3. Try uploading a JPEG or PNG whose width or height is above 4000 pixels. It must be rejected before storage. An ordinary image within the limit should still upload.
4. Try uploading a valid PDF with 51 pages. It must be rejected before storage. A PDF with 50 pages or fewer should still upload.
5. Export marks with a student or text field beginning with `=`, `+`, `-`, `@`, or a tab. The CSV cell must be prefixed with an apostrophe; ordinary values must remain readable.
6. Confirm both marking instruction files begin with the untrusted student-answer instruction.

## Boundaries

- No database schema, API role, branch-exam privilege, faculty review, mark correction, or cloud-storage changes were made.
- Phase 2 and Phase 3 items remain unbuilt.

## Engineering principles

- Applied: server-side query bounds, upload validation before storage, service-level page validation, and existing local storage remain in place.
- Deviation: none.

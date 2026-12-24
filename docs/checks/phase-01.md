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

## Targeted rate limiting: security plan Phase 1

Run the limiter and security integration tests:

```sh
mvn -q -Dtest=RateLimitFilterTest,AuthSessionControllerTest,ExamControllerBranchAccessTest test
```

With the application running, send six `POST /login` requests from the same client IP within 15 minutes; the sixth should return HTTP 429 and `Retry-After`. Send four imports as the same branch-controller account and four password resets as the same Super Admin account within one minute; the fourth request to each endpoint should return 429. A different actor should have a separate limit.

Limits use an in-process sliding window and expire after a window of inactivity. No database migration or shared rate-limit infrastructure is used.

For this rate-limit phase, no faculty schema/import changes, distributed limiter, or persistent limit state were added. Existing security roles still govern the protected endpoints.

- Applied: edge filtering, validated configuration, per-client/per-actor limits, clear HTTP 429 responses, and focused tests.
- Deviation: used a JDK-only sliding-window implementation because Maven Central was unavailable and no rate-limit library was cached; a library dependency would have left the build unresolved in this environment.

## Global exception handling: production hardening Phase 1

Run the focused exception and security checks:

```sh
mvn -o -q -Dtest=GlobalExceptionHandlerTest,AuthSessionControllerTest,RoleAccessReviewTest test
```

With the application running, an unauthenticated request to `/api/settings` should return HTTP 401 with `timestamp`, `statusCode`, `error`, `message`, and `path`. An authenticated non-admin request to the same route should return HTTP 403 with the same fields. Existing request status codes and messages, including 404 responses, should be preserved in that shape. Validation failures include the relevant field names. Unexpected exceptions return a generic 500 message without exception details.

The public `/api/auth/session` route retains its existing empty 401 response when no session is present. Page authentication continues to redirect to `/login`. No database schema or successful API response changes were made.

- Applied: one response DTO and global MVC handling, clean API security responses, page login redirect preservation, and focused handler/security tests.
- Deviation: `EntityNotFoundException` is not used by this JDBC project; existing `ResponseStatusException` 404s are normalized instead.

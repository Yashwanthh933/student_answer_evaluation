## Check

No additional software, API key, or database is needed for the automated access checks. From the project folder run:

```sh
mvn test
```

The checked-in `RoleAccessReviewTest` asserts that scanners are refused exam, question-paper, rubric, user, settings, transcription, and marking GET routes; it also asserts that Exam Controllers are refused user, settings, transcription, and marking GET routes. `SubmissionReadServiceOwnershipTest` checks the scanner username is included in the page lookup, and the role test checks disabled sessions are redirected. These tests use an isolated web context and mocked services. The Exam Controller denial assertions for transcription and marking are stale after Phase 25: current security allows that role to review, read, and mark. The test source has not been updated in this documentation-only task, so those assertions do not match the current configuration.

For the manual ownership check, start PostgreSQL and the app using **Run** above. Sign in as scanner A, open one of their page images from **Submissions**, and copy its URL. Sign out, sign in as scanner B, and open the copied URL. The app should return `404` and not display the image.

Built in Phase 23: endpoint and file access review, automated role/disabled-account checks, and an ownership-condition test for scanner page fetches.

Not built in Phase 23: new user-facing features, student identity, automatic processing, or later modules.

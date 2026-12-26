# Answer Script App

The app is built one phase at a time. Phases 1–27, 29–46 are implemented; Phase 28 is deferred until Phase 27 has been used on real scripts.

## Requirements on macOS

Install Homebrew if it is not already installed:

```sh
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
```

Install Java 25, PostgreSQL 18, Maven, and Node.js with npm:

```sh
brew install openjdk@25 postgresql@18 maven node
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$(brew --prefix postgresql@18)/bin:$PATH"
java -version
mvn -version
npm --version
```

## One-time local database setup

Start PostgreSQL and create the app role and database. `createuser` asks for the database password:

```sh
brew services start postgresql@18
createuser --pwprompt answer_app
createdb --owner=answer_app answer_scripts
```

If `answer_app` already exists, set or change its password with `psql -d postgres`, then enter `\password answer_app` and `\q` at the `psql` prompt. If `answer_scripts` already exists, skip `createdb`.

## Run

In each new development Terminal window, activate the `local` profile and set the database password and the three demo passwords before the first app startup. Only the `dev` and `local` profiles create demo users. If the users table is empty, the app creates whichever of the accounts `scanner`, `paper_uploader`, and `super_admin` have a supplied password, storing BCrypt hashes. This one-time bootstrap does not run in the default or production profile; restarting with existing users does not change passwords or create duplicates. The `paper_uploader` account has the `EXAM_CONTROLLER` role. Flyway applies database migrations at startup.

`mvn package` runs `npm ci` and `npm run build` before Maven copies resources, so a clean checkout packages the React application in `src/main/resources/static/app`.

```sh
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$(brew --prefix postgresql@18)/bin:$PATH"
export SPRING_PROFILES_ACTIVE=local
export DB_URL=jdbc:postgresql://localhost:5432/answer_scripts
export DB_USERNAME=answer_app
read -s DB_PASSWORD
export DB_PASSWORD
echo
read -s DEMO_SCANNER_PASSWORD
export DEMO_SCANNER_PASSWORD
echo
read -s DEMO_UPLOADER_PASSWORD
export DEMO_UPLOADER_PASSWORD
echo
read -s DEMO_SUPER_ADMIN_PASSWORD
export DEMO_SUPER_ADMIN_PASSWORD
echo
mvn spring-boot:run
```

Keep this Terminal window open while using the app. Press `Control-C` to stop it. The Super Admin creates each Branch Examination Controller in Users and assigns one configured branch. A branch controller imports faculty with required `name,email` and optional `designation` CSV columns. The server derives the branch from the signed-in account, generates a unique username from the email local part, and uses the assigned branch as the new profile's primary department. New faculty accounts receive a one-time temporary password and can sign in with either username or email and the same password; they must change the temporary password at first login.

Before saving provider API keys in System settings, set `MODEL_CREDENTIAL_MASTER_KEY` to a persistent Base64-encoded 32-byte secret in the app environment. Generate it once and keep a protected backup; saved credentials cannot be decrypted if this value is lost or changed. Provider environment variables remain the fallback. The app does not automatically load `.env` files.

## Current status

Each implemented phase's checks and boundaries are kept in a separate file:

Manual checks still pending are listed in [UNVERIFIED.md](docs/UNVERIFIED.md).

- [Phase 01 checks and boundaries](docs/checks/phase-01.md)
- [Phase 02 checks and boundaries](docs/checks/phase-02.md)
- [Phase 03 checks and boundaries](docs/checks/phase-03.md)
- [Phase 04 checks and boundaries](docs/checks/phase-04.md)
- [Phase 05 checks and boundaries](docs/checks/phase-05.md)
- [Phase 06 checks and boundaries](docs/checks/phase-06.md)
- [Phase 07 checks and boundaries](docs/checks/phase-07.md)
- [Phase 08 checks and boundaries](docs/checks/phase-08.md)
- [Phase 09 checks and boundaries](docs/checks/phase-09.md)
- [Phase 10 checks and boundaries](docs/checks/phase-10.md)
- [Phase 11 checks and boundaries](docs/checks/phase-11.md)
- [Phase 12 checks and boundaries](docs/checks/phase-12.md)
- [Phase 13 checks and boundaries](docs/checks/phase-13.md)
- [Phase 14 checks and boundaries](docs/checks/phase-14.md)
- [Phase 15 checks and boundaries](docs/checks/phase-15.md)
- [Phase 16 checks and boundaries](docs/checks/phase-16.md)
- [Phase 17 checks and boundaries](docs/checks/phase-17.md)
- [Phase 18 checks and boundaries](docs/checks/phase-18.md)
- [Phase 19 checks and boundaries](docs/checks/phase-19.md)
- [Phase 20 checks and boundaries](docs/checks/phase-20.md)
- [Phase 21 checks and boundaries](docs/checks/phase-21.md)
- [Phase 22 checks and boundaries](docs/checks/phase-22.md)
- [Phase 23 checks and boundaries](docs/checks/phase-23.md)
- [Phase 24 checks and boundaries](docs/checks/phase-24.md)
- [Phase 25 checks and boundaries](docs/checks/phase-25.md)
- [Phase 26 checks and boundaries](docs/checks/phase-26.md)
- [Phase 27 checks and boundaries](docs/checks/phase-27.md)
- [Phase 29 checks and boundaries](docs/checks/phase-29.md)
- [Phase 30 checks and boundaries](docs/checks/phase-30.md)
- [Phase 31 checks and boundaries](docs/checks/phase-31.md)
- [Phase 32 checks and boundaries](docs/checks/phase-32.md)
- [Phase 33 checks and boundaries](docs/checks/phase-33.md)
- [Phase 34 checks and boundaries](docs/checks/phase-34.md)
- [Phase 35 checks and boundaries](docs/checks/phase-35.md)
- [Phase 36 checks and boundaries](docs/checks/phase-36.md)
- [Phase 37 checks and boundaries](docs/checks/phase-37.md)
- [Phase 38 checks and boundaries](docs/checks/phase-38.md)
- [Phase 39 checks and boundaries](docs/checks/phase-39.md)
- [Phase 40 checks and boundaries](docs/checks/phase-40.md)
- [Phase 41 checks and boundaries](docs/checks/phase-41.md)
- [Phase 42 checks and boundaries](docs/checks/phase-42.md)
- [Phase 43 checks and boundaries](docs/checks/phase-43.md)
- [Phase 44 checks and boundaries](docs/checks/phase-44.md)
- [Phase 45 checks and boundaries](docs/checks/phase-45.md)
- [Phase 46 checks and boundaries](docs/checks/phase-46.md)
- [Phase 47 checks and boundaries](docs/checks/phase-47.md)
- [Phase 48 checks and boundaries](docs/checks/phase-48.md)
- [Phase 49 checks and boundaries](docs/checks/phase-49.md)

## Endpoint access review

All authenticated access below requires an enabled account. Unlisted routes require authentication by default.

| Page or endpoint | Allowed role(s) | Extra check |
|---|---|---|
| `/`, `/actuator/health`, `/login` | Public | Health reports application and PostgreSQL status. |
| `/csrf` | SCANNER, EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER, SUPER_ADMIN, FACULTY | Requires an authenticated session. |
| `/upload.html`, `GET /api/submissions/open-exams`, `GET /api/submissions/exam-filters`, `POST /api/submissions` | SCANNER | Upload stores the authenticated scanner user ID; open exams and exact exam/paper pairing are rechecked. A successful upload opens student confirmation. |
| `/confirm-student.html`, `/api/submissions/{id}/student-confirmation/**` | SCANNER | Submission lookup and first-page access require the owning scanner; confirmation stores the student, confirmer, time, and acknowledged warnings. |
| `GET /api/submissions`, `/submissions.html`, and `/api/submissions/{id}/pages/{page}/image` | SCANNER | Returns own submissions only; unconfirmed submissions link to confirmation; page lookup checks submission, page, and scanner ownership. |
| `/submissions.html`, `/browse.html`, `/api/submission-browser/**` | SCANNER, EXAM_CONTROLLER, SUPER_ADMIN | Submission browsing accepts `page` (default 0) and `size` (default 50, maximum 200) with server-side limits. Student details and counts follow scanner ownership. Processing stage, job state, and failure reason are returned only to Exam Controllers and Super Admins. |
| `POST /api/submission-browser/submissions/{id}/student-link/**` | EXAM_CONTROLLER | Corrections recheck the roll number and required warnings; every changed link records old/new students, actor, and time. |
| `/app/#/workspace/exams` (`/exams.html` redirects), basic `/api/exams` routes | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch controller can create and update exams only in the account's assigned branch; lists, reference data, and subject offerings are branch-filtered. Global Exam Controller retains all-branch access. |
| `/api/exams/{examId}/question-papers` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Upload checks the exam's branch in the service. |
| `/api/exams/{examId}/choice-rules` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch controller can edit choice rules only for exams in the account's assigned branch; the service checks exam scope. |
| `/api/exams/*/final-marks.csv`, `/api/exams/final-marks/**`, `/api/review-assignments/**` | EXAM_CONTROLLER | Assignments, corrections and final-mark exports remain in the global Exam Controller workflow. |
| `/roll-call.html`, `GET /api/roll-call/exams/{examId}` and `/api/roll-call/exams/{examId}/students/{studentId}` | EXAM_CONTROLLER, SUPER_ADMIN | Exam Controller can review and follow exam-scoped roll-call links; Super Admin is read-only. SCANNER and other roles are refused. Lists are paginated. |
| `/my-reviews.html`, `GET /api/my-reviews` | FACULTY | Lists only the signed-in faculty member's active assignments, without student identity. |
| `/my-review.html`, `GET /api/my-reviews/{submissionId}`, `GET /api/my-reviews/{submissionId}/pages/{page}/image`, `POST /api/my-reviews/{submissionId}/marks`, `POST /api/my-reviews/{submissionId}/marks/batch`, `POST /api/my-reviews/{submissionId}/approve` | FACULTY | Requires an active assignment for the signed-in faculty member. First open snapshots the latest successful marking run. Per-question edits accept an optional reason. Batch submission requires every saved rubric unit, records each change, and finalizes marks using the saved choice rules. Mark edits and approval are refused after finalization. |
| `/review-result.html`, `GET /api/review-results/{submissionId}` | FACULTY, EXAM_CONTROLLER, SUPER_ADMIN | Faculty must own the active assignment. The Exam Controller and Super Admin can read finalized results; only the Exam Controller can correct marks. Results contain no student identity. |
| `POST /api/review-results/{submissionId}/marks` | EXAM_CONTROLLER | Requires approved final marks and a reason; correction updates `final_marks`, recalculates totals, and appends to `mark_changes`. |
| `/question-paper.html`, `/api/question-papers/**` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch controller sees papers only for assigned-branch exams; upload checks branch scope. Paper rows are tied to their exam; no direct PDF download route. |
| `/rubric.html`, `/api/rubrics/**` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch controller lists, views, and edits rubrics only for assigned-branch exams; the service checks exam scope. |
| `/students.html`, `GET /api/students`, `GET /api/students/imports`, `POST /api/students/imports` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch controller sees and imports only the assigned branch; CSV rows for another branch are rejected. Imports never delete students. |
| `GET /api/students/groups`, `GET /api/students/roster`, `PUT /api/students/{id}`, `DELETE /api/students/{id}` | EXAM_CONTROLLER, BRANCH_EXAM_CONTROLLER | Branch scope applies to browsing and changes. Updates check the last change time; deletion is limited to records without submission or correction links. Changes are recorded. |
| `/app/#/workspace/faculty` (`/faculty.html` redirects), `/api/faculty/**` | BRANCH_EXAM_CONTROLLER | Only Branch Examination Controllers can list or import faculty; other roles receive 403. Faculty profiles are restricted to the assigned branch. Imports require `name,email`, accept optional `designation`, and derive branch and primary department from the controller's account. Usernames are generated uniquely; faculty can sign in with username or email and the same password. New accounts receive a one-time temporary password and must change it before using the app. CSV imports are limited to 3 requests per minute per actor. |
| `/branch-submissions.html`, `/api/branch-submissions/**` | BRANCH_EXAM_CONTROLLER | Exam and submission lookups are restricted to the signed-in account's branch; the dashboard shows year → exam, roster counts, missing/unlinked counts and paginated submission/processing statuses. |
| `/app/#/workspace/system` (`/settings.html` redirects), `/api/settings/**`, `/api/admin/**` | SUPER_ADMIN | Provider keys can be set or cleared through `/api/settings/models/{modelId}/credential`; responses return only presence and a masked preview. Database keys are AES-256-GCM encrypted with `MODEL_CREDENTIAL_MASTER_KEY`; the provider environment variable is used when no database override exists. Service and route checks require SUPER_ADMIN. Admin system status reports current JVM values. |
| `/app/#/workspace/users` (`/users.html` redirects), `/api/users/**` | SUPER_ADMIN | Includes the latest 50 user-management audit entries; last enabled Super Admin cannot be disabled. Password resets are limited to 3 requests per minute per actor. |
| `/processing.html`, `GET /api/processing/dashboard`, `GET /api/processing/jobs` | EXAM_CONTROLLER, SUPER_ADMIN | Processing counts, paginated job history, and exam progress; retry capability is shown only to the Exam Controller. |
| `GET /api/transcriptions/jobs/{jobId}` | EXAM_CONTROLLER, SUPER_ADMIN | Read-only job status; SCANNER is refused. |
| `POST /api/processing/jobs/{jobId}/retry` | EXAM_CONTROLLER | Only failed jobs can be retried; each failed job has at most one retry row, and history is retained. |
| `/app/#/workspace/read-mark` for EXAM_CONTROLLER and `/app/#/workspace/saved-results` for SUPER_ADMIN (`/transcription.html` redirects by role), `GET /api/transcriptions/**`, `GET /api/marking/**` | EXAM_CONTROLLER, SUPER_ADMIN | Super Admin is read-only; Exam Controller can review saved results and inputs. |
| `POST /api/transcriptions/submissions/{submissionId}/read`, `POST /api/marking/submissions/{submissionId}/runs`, `POST /api/marking/submissions/{submissionId}/rubric-runs` | EXAM_CONTROLLER | Queues reading or either marking mode; SUPER_ADMIN and SCANNER are refused. |
| `/app/#/change-password` (`/change-password.html` redirects), `POST /api/auth/change-password` | All authenticated roles | Verifies the current password and password rules. |
| `POST /login`, `POST /logout` | Public login; authenticated users may log out | Login accepts username for all roles and email for Faculty accounts. Login is limited to 10 attempts per 15 minutes per client IP. Exceeded limits return HTTP 429 with `Retry-After`. Disabled accounts cannot authenticate; disabled sessions are invalidated on their next request. |

Student roster records are not sent to an AI provider. Reading requests contain the submitted page images and reading instructions; marking requests contain saved answer text, question-paper pages, and (when used) the saved rubric. AI roll-number suggestions are deferred with optional Phase 28.

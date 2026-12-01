# Answer Script App

The app is built one phase at a time. Phases 1–27 and 29–37 are implemented; optional Phase 28 is deferred until Phase 27 has been used on real scripts.

## Requirements on macOS

Install Homebrew if it is not already installed:

```sh
/bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
```

Install Java 25, PostgreSQL 18, and Maven:

```sh
brew install openjdk@25 postgresql@18 maven
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$(brew --prefix postgresql@18)/bin:$PATH"
java -version
mvn -version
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

In each new Terminal window, set the database password and the three demo passwords before the first app startup. If the users table is empty, the app creates whichever of the accounts `scanner`, `paper_uploader`, and `super_admin` have a supplied password, storing BCrypt hashes. This one-time bootstrap is for development; restarting with existing users does not change passwords or create duplicates. The `paper_uploader` account now has the `EXAM_CONTROLLER` role and keeps the existing question-paper page. Flyway applies database migrations at startup.

```sh
export JAVA_HOME="$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$(brew --prefix postgresql@18)/bin:$PATH"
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

Keep this Terminal window open while using the app. Press `Control-C` to stop it.

## Current status

Each implemented phase's checks and boundaries are kept in a separate file:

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

## Endpoint access review

All authenticated access below requires an enabled account. Unlisted routes require authentication by default.

| Page or endpoint | Allowed role(s) | Extra check |
|---|---|---|
| `/`, `/actuator/health`, `/login` | Public | Health reports application and PostgreSQL status. |
| `/csrf` | SCANNER, EXAM_CONTROLLER, SUPER_ADMIN | Requires an authenticated session. |
| `/upload.html`, `GET /api/submissions/open-exams`, `GET /api/submissions/exam-filters`, `POST /api/submissions` | SCANNER | Upload stores the authenticated scanner user ID; open exams and exact exam/paper pairing are rechecked. A successful upload opens student confirmation. |
| `/confirm-student.html`, `/api/submissions/{id}/student-confirmation/**` | SCANNER | Submission lookup and first-page access require the owning scanner; confirmation stores the student, confirmer, time, and acknowledged warnings. |
| `GET /api/submissions`, `/submissions.html`, and `/api/submissions/{id}/pages/{page}/image` | SCANNER | Returns own submissions only; unconfirmed submissions link to confirmation; page lookup checks submission, page, and scanner ownership. |
| `/submissions.html`, `/browse.html`, `/api/submission-browser/**` | SCANNER, EXAM_CONTROLLER, SUPER_ADMIN | Supports combined exam and identity filters; student details and counts follow scanner ownership. Processing stage, job state, and failure reason are returned only to Exam Controllers and Super Admins. Student-link history reads are scoped for scanners. |
| `POST /api/submission-browser/submissions/{id}/student-link/**` | EXAM_CONTROLLER | Corrections recheck the roll number and required warnings; every changed link records old/new students, actor, and time. |
| `/exams.html`, `/api/exams/**` (including exam paper-upload route) | EXAM_CONTROLLER | Exam changes record the authenticated creator/updater. |
| `/question-paper.html`, `/api/question-papers/**` | EXAM_CONTROLLER | Paper rows are tied to their exam and uploader; no direct PDF download route. |
| `/rubric.html`, `/api/rubrics/**` | EXAM_CONTROLLER | Rubric changes record the authenticated editor. |
| `/students.html`, `GET /api/students`, `GET /api/students/imports`, `POST /api/students/imports` | EXAM_CONTROLLER | Scanner and Super Admin are refused; import history records uploader, timestamp, filename, counts, and row outcomes. Imports never delete students. |
| `/settings.html`, `/api/settings/**`, `/api/admin/**` | SUPER_ADMIN | Provider keys remain in environment configuration. Admin system status reports current JVM values. |
| `/users.html`, `/api/users/**` | SUPER_ADMIN | Includes the latest 50 user-management audit entries; last enabled Super Admin cannot be disabled. |
| `/processing.html`, `GET /api/processing/dashboard`, `GET /api/processing/jobs` | EXAM_CONTROLLER, SUPER_ADMIN | Processing counts, paginated job history, and exam progress; retry capability is shown only to the Exam Controller. |
| `GET /api/transcriptions/jobs/{jobId}` | EXAM_CONTROLLER, SUPER_ADMIN | Read-only job status; SCANNER is refused. |
| `POST /api/processing/jobs/{jobId}/retry` | EXAM_CONTROLLER | Only failed jobs can be retried; each failed job has at most one retry row, and history is retained. |
| `/transcription.html`, `GET /api/transcriptions/**`, `GET /api/marking/**` | EXAM_CONTROLLER, SUPER_ADMIN | Super Admin is read-only; Exam Controller can review saved results and inputs. |
| `POST /api/transcriptions/submissions/{submissionId}/read`, `POST /api/marking/submissions/{submissionId}/runs`, `POST /api/marking/submissions/{submissionId}/rubric-runs` | EXAM_CONTROLLER | Queues reading or either marking mode; SUPER_ADMIN and SCANNER are refused. |
| `/change-password.html`, `POST /api/auth/change-password` | All authenticated roles | Verifies the current password and password rules. |
| `POST /login`, `POST /logout` | Public login; authenticated users may log out | Disabled accounts cannot authenticate; disabled sessions are invalidated on their next request. |

Student roster records are not sent to an AI provider. Reading requests contain the submitted page images and reading instructions; marking requests contain saved answer text, question-paper pages, and (when used) the saved rubric. AI roll-number suggestions are deferred with optional Phase 28.

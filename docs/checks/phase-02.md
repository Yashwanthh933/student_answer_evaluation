## Check

On the health page, select **Scanner sign in**.

- Enter username `scanner` and a wrong password. The login form should reject it and show an error.
- Enter username `scanner` and the password you set in `DEMO_SCANNER_PASSWORD`. You should land on the scanner upload page.

## Phase 2: account, faculty, evaluation and exam management migration

Build and check the frontend from `frontend/`:

```sh
npm test
npm run build
```

From the project root, run the focused backend checks:

```sh
mvn -q -Dtest=ExamServiceBranchScopeTest,ExamControllerBranchAccessTest,FacultyReviewServiceTest,LegacyWorkspaceRedirectControllerTest test
```

With the app running, check these role-specific paths and workflows:

- Sign in as a Branch Examination Controller. Open **Exams**, create and update an exam in the assigned branch, then request an exam from another branch by ID. The other branch's exam must be unavailable. Open **Faculty**, import a CSV, and confirm the import summary and one-time credentials appear.
- On **Exams**, confirm the subject list loads without a permission error and contains only mappings for the signed-in branch, including before selecting a year or semester. On **Faculty**, the “All profiles in this branch” filter must not include profiles linked only to other branches.
- Sign in as Super Admin. Open **Users**, create a user, reset its password, and enable or disable it. Open **System and model settings** and check that the existing settings API loads.
- Sign in as Exam Controller and open **Read and mark**. Sign in as Super Admin and open **Saved results**; saved results remain read only.
- Change a password from the account menu. An account marked as requiring a password change should be sent directly to the React password form.
- Open each old URL (`/settings.html`, `/users.html`, `/faculty.html`, `/transcription.html`, `/change-password.html`). It should redirect to the matching React route while preserving the existing role-specific destination for transcription.

Phase 2 does not add API endpoints or database migrations. The existing REST endpoints remain the API surface for the React pages.

## Faculty schema and branch-scoped import: security plan Phase 2

Run the faculty and role-access checks:

```sh
mvn -q -Dtest=FacultyBranchScopePostgresTest,BranchControllerAccessTest test
cd frontend && npm test && npm run build
```

Sign in as a Branch Examination Controller and import rows with `username,display_name,department,email,designation,branch`. Confirm the profile is assigned to the signed-in controller's branch even when the CSV `branch` value names a different branch. Repeat an email in the CSV and confirm only its duplicate row is rejected while later rows still import. Reimport a row with optional fields blank and confirm existing email/designation values remain.

Confirm `EXAM_CONTROLLER`, `SUPER_ADMIN`, SCANNER, and FACULTY receive HTTP 403 for both faculty listing and import. Faculty responses show the scoped branch and `ACTIVE`/`INACTIVE` status.

The incremental migration adds nullable email and designation fields with a case-insensitive unique email index. Name remains `users.display_name`, branch remains `faculty_branches.branch`, and status is derived from the existing enabled-account flag. Existing CSV headings remain valid; email and designation are optional.

- Applied: additive migration, DB uniqueness, service-level role and branch checks, server-derived branch assignment, duplicate-row skipping with warning logs that omit email values, and focused tests.
- Deviation: email and designation are optional to keep existing CSV imports compatible; blank optional values preserve saved data.

## Academic-year exam uniqueness: production hardening Phase 2

Run the service and API checks:

```sh
mvn -o -q -Dtest=ExamAcademicYearTest,ExamServiceBranchScopeTest,ExamControllerBranchAccessTest test
cd frontend && npm test && npm run build
```

With PostgreSQL running, verify the migration and database constraint:

```sh
mvn -o -q -Dtest=ExamCatalogMigrationPostgresTest test
```

Create an exam for a subject, study year, semester, regulation, branch, and academic year. Creating that same exam again should return HTTP 409 with a readable message. The same exam type should remain allowed for a different subject or a different academic year. Update an existing exam and confirm its saved academic year is retained.

`academic_year` is an additive required column. Existing records are backfilled from the calendar year in `exam_date`; new form submissions default to the current calendar year and its successor. The existing `year` field remains the student's study year. The successful exam response shape is unchanged; academic year is accepted on create and the service retains it during updates.

- Applied: incremental migration, DB uniqueness, service duplicate check and conflict translation, create form validation, and existing response error display for HTTP 409.
- Deviation: the schema stores branch as text and exams as subject offerings, so the uniqueness key uses `branch` and `subject_mapping_id` in addition to name, regulation, study year, semester, and academic year. Legacy rows without a subject mapping remain allowed.

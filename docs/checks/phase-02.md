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

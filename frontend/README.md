# React workspace

## Current status

Phase 1 provides the workspace shell and navigation. Phase 2 provides the Scanner's new-submission and student-confirmation screens. Phase 3 adds submission lists, browsing and the branch submission summary. Phase 4 adds exam and question-paper management. Phase 5 adds the student roster and faculty profile list. Phase 6 adds rubric editing, saved evaluation results, manual reading and marking, and the processing monitor. Phase 7 integrates roll call, submission deep links, keyboard navigation and page recovery. Phase 8 adds faculty review, mark changes and final approval. Phase 9 adds final-mark corrections and history. Phase 10 adds system status and model selection. Faculty import and user management remain on their existing pages.

The student workspace now groups by branch and year, supports an optional regulation filter, and offers individual edits and deletion of unlinked records. Faculty profiles can be searched and filtered by department.

### Legacy page links

Old links for exams, students, question papers, rubrics, browsing, branch submissions, processing, roll call, scanning and reviews redirect to their workspace screens. The redirects carry the old page selection where the workspace supports it. The sign-in, password, account, faculty import, system settings, submission list, reading and marking, and approved result pages still use their existing HTML workflows.

### Check the student workspace

1. Open **Students** as an Examination Controller. Choose a branch, then a year. A branch controller opens directly at the assigned branch's years.
2. Import a UTF-8 CSV with `roll number,student name,branch,year,section` headings. Names should appear after reimport. An optional `regulation` column accepts values such as `R23` and `R26`.
3. Edit a record and confirm the updated value appears. For a disposable unlinked record, choose **Delete** and confirm. Linked records should be refused.
4. Open **Faculty** and use the name and department filters. The CSV import link still opens the existing faculty page.

### Run

Use Node.js 24 and start PostgreSQL and Spring Boot using the [project run instructions](../README.md#run). From the repository root, build the workspace.

```sh
cd frontend
npm ci
npm test
npm run build
```

Restart Spring Boot after building, then open [the workspace](http://localhost:8080/app/).

For frontend development, run Spring Boot separately and use `npm run dev` from `frontend`. The Vite server is available at [http://127.0.0.1:5173/app/](http://127.0.0.1:5173/app/). The default Spring Boot target is port 8080. Set `SPRING_API_TARGET` if it runs on another port.

### Check Phase 10

1. Open **System and model settings** in the Super Admin workspace.
2. Check application and PostgreSQL status, uptime, heap usage and processor count. Runtime information refreshes every 15 seconds.
3. Choose an available model and save the selection. Reload the page and check the saved selection.
4. Check the empty and unavailable model states using a test environment.

Automated tests cover the settings form and runtime display. A running backend is needed to verify saved settings.

### Check Phase 9

1. Open a finalized test submission from **Exams and assignments** or **Read and mark**.
2. Expand a question's correction form. Check that a reason is required and marks stay within the maximum.
3. Save a correction and check the updated total and history.
4. View the final result from a read-only workspace and check that correction forms are absent.

Automated tests cover the result display and shared mark validation. Saving a correction requires a running backend and test data.

### Check Phase 8

1. Open **My reviews** with a faculty account that has an assigned marked test script.
2. Open a review and inspect the pages, transcription, AI explanation and counted status.
3. Try an empty reason and a mark outside the question maximum. Save a valid mark with a reason and check the updated total.
4. Approve the saved marks on a complete test review. Check the final result and the **Finalized** status in the list.
5. Check an account with no assigned scripts for the empty state.

The automated tests cover review rendering and mark validation. Approval and saved totals require a running backend and test data.

### Check Phase 7

1. Open **Roll call** as an Examination Controller or Super Admin. Select an exam and compare the expected, received, missing, duplicate, unlinked and outside-branch/year counts with the existing roll-call page.
2. Open a student from the missing list, then return to roll call. If duplicate or unlinked submissions exist, follow a submission link and check that the matching row opens in the submissions list. Check pagination when there are enough records.
3. From **Exams**, open an exam's **Open roll call** link. Use the breadcrumb to return to workspace home.
4. Navigate with the keyboard. Use **Skip to content**, check the sidebar's scrolling on a short screen, and open and close the navigation on a narrow screen.
5. Open a remaining existing page, such as **My reviews**, from its workspace. Check the handoff in both the production workspace and the Vite development server.

The automated checks cover roll-call pagination, link generation, static rendering and opening a selected submission on its table page. Live browser and database checks remain manual.

### Check workspace notifications and navigation

1. Collapse the desktop sidebar. Hover over a navigation icon or focus it with the keyboard to see its label.
2. When a request fails, check its inline message. Repeated identical notifications should share one toast.
3. Check that a generic server error includes its HTTP status when available.

### Check Phase 6

1. Open **Rubrics** as an Examination Controller or Branch Examination Controller. Select an exam, edit a test rubric and save it. Check the covered questions and warnings. Switch exams with unsaved edits to check the discard prompt.
2. As an Examination Controller, open **Read and mark** and select a test submission. Inspect its pages and saved readings. If a successful reading and question paper are available, the marking actions become available. Rubric marking also requires a saved rubric.
3. For an end-to-end check, queue reading and then marking on a test submission. These actions can use the configured AI provider and incur costs. Check the job status and the saved result, including question marks and any rubric snapshot.
4. Open **Processing**. Filter by status, type or exam, refresh and page through the job list. Retry an eligible failed job only when it is safe to run it again.
5. As Super Admin, open **Saved results** and **Processing monitor**. Check that saved results and job statuses are visible without reading, marking or retry controls.

The automated checks cover workflow decisions and static rendering. They do not call AI providers or run the live Spring Boot and PostgreSQL workflow.

### Check Phase 5

1. Open **Students** as an Examination Controller or Branch Examination Controller. Search for a test roll number, clear the search and check pagination on a larger roster.
2. Import a test CSV using the headings configured in `config/student-list-columns.json`. Check the added, updated, unchanged and rejected counts, then expand the import history. Use test records because imports update the database.
3. Open **Faculty** as a Branch Examination Controller. Check the assigned profiles and the link to the existing faculty page.
4. Check that the existing **Users** workflow still opens from the Super Admin workspace.

The roster tests cover CSV validation, import summaries and static rendering. The live import and database checks remain manual.

### Check Phase 4

1. Open **Exams** with an Examination Controller test account. Choose an examination type, regulation, branch, year, semester and subject. Check the course code, create the exam, then edit its date or status. R23 has mappings for 11 programmes. R25 currently has mappings for nine programmes; CST and Networks have R23 mappings only. See the [MITS syllabus sources](../config/subject-catalog-sources.md).
2. Repeat with a Branch Examination Controller. Check that the assigned branch is shown and the exam appears in the branch list.
3. Follow **Question paper** from an exam card. Upload a test PDF of at most 15 MB and check that it appears as current. Upload a second test PDF and check that the first appears as replaced.
4. With the global Examination Controller, expand **Marking structure and choice rules** on an exam card. Use an exam with a rubric to check saving a choice rule.
5. Expand **Review assignments** to inspect the available faculty and existing assignments. Use test submissions when checking distribution or reassignment. Check the finalized-marks CSV on an exam with finalized results.

`npm test` covers exam form data, catalog filtering, PDF selection validation and static rendering of the two screens. These tests do not run Spring Boot or PostgreSQL. Use the steps above for the live workflow.

### Check Phase 3

1. As Scanner, open **My submissions**. Apply and clear filters, expand a row to view its pages, and open **Confirm student** for a scanned script.
2. Open **Browse submissions**. Expand a branch, year and semester, then select an exam. Check that the list opens with the matching filter.
3. As Examination Controller, open **Submissions**. Expand a script and open **Correct student link**. With test data, check a roll number, review any warnings and save a correction. Verify the history and refreshed list.
4. As Super Admin, open **All submissions** and **Browse submissions**. Check the processing and evaluator details on an expanded row.
5. As Branch Examination Controller, open **Branch submissions**. Select a year and examination. Check expected, submitted, missing and unlinked counts, statuses and pagination.

### Check Phase 2

1. Open **New submission**. Verify the branch, year and semester filters and the open-exam list. An exam needs a current question paper.
2. Select an exam. Add sample JPEG or PNG pages, including page 1. Insert a page, move pages up and down, and remove one.
3. Submit the pages. Verify the confirmation screen opens with the first page. Enter a registered test student's roll number, check the details, then confirm.
4. Try an unknown roll number to check suggestions. Where applicable, verify the branch/year and duplicate warnings require acknowledgment.

Confirmation uses the existing processing workflow and may queue an AI reading job. Use test data and account for any model usage.

The automated tests cover page ordering, image selection, upload manifests, filter URLs, status labels, browse counts and static rendering of the new submission screens. They do not exercise a live Spring Boot or PostgreSQL workflow.

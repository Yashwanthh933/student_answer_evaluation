## Check

No additional software, API key, or database is needed beyond the **Run** setup above. The app reads branch, year, and semester choices from `config/reference-data.json` and R25 subject/course mappings from `config/subject-catalog.json`. The catalog contains 459 coded offerings across the nine app branches, extracted from the supplied syllabus tables. There is no regulation selector because R25 is currently the only available regulation.

Each catalog offering uses this shape:

```json
{
  "regulation": "R25",
  "offerings": [
    {
      "id": "unique-offering-id",
      "branch": "CSE",
      "year": 2,
      "semester": 1,
      "subjectName": "official subject name",
      "courseCode": "official course code"
    }
  ]
}
```

Use one row for each branch/year/semester subject mapping. A common subject in another branch or semester gets another row and can have a different course code. The catalog uses the CSE (DS) syllabus for the app's **Data Science** branch. The separate CSE (AI & DS) PDF is for a 2026-admission program not represented in the requested branch list, so it was not mixed into Data Science. Year 3 and 4 syllabus tables are labeled tentative in the PDFs and are included as printed. If you edit the catalog, reload the Exams page to read it.

1. Sign in as an Exam Controller and open **Exams**. The Subject list shows all rows while any branch/year/semester choice is unset. After all three are selected it shows only that combination. Choose a subject and confirm its course code fills automatically and cannot be edited. Choose a subject from the unfiltered list and confirm its branch, year, and semester are filled. Create an exam. A deliberately mismatched mapping/branch/year/semester sent to the API should be refused.
2. Confirm existing exams still display. Older exams without a catalog mapping show their semester as unspecified and can still have their name, date, and status edited without receiving invented values. Under Phase 25, only the Exam Controller can open or edit **Exams**.
3. Upload a PDF for an OPEN exam. Sign in as a scanner and open **New submission**. Filter by branch, year, and semester; the exam picker should show matching OPEN exams that have a current question paper, with subject, code, academic details, and paper name. An OPEN exam without a current paper should not appear. Select the exam; no separate paper choice is needed. **My submissions** is a separate link beside the scanner workspace entry.
4. Submit a script, then inspect its stored exam and paper IDs. In a Terminal window from the project folder, run:

   ```sh
   read -s PGPASSWORD
   export PGPASSWORD
   echo
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT s.id AS submission_id, s.exam_id, e.name AS exam, s.question_paper_id, qp.display_filename AS saved_paper FROM answer_submissions s JOIN exams e ON e.id = s.exam_id LEFT JOIN question_papers qp ON qp.id = s.question_paper_id ORDER BY s.created_at DESC LIMIT 10;"
   unset PGPASSWORD
   ```

   Each new submission should have an exam ID and a question-paper ID for a paper belonging to that exam. The database also enforces that pairing.
5. Replace the exam's PDF. The earlier submission must keep its original paper ID. A new submission should store the replacement paper ID. Existing saved marking runs remain tied to their saved paper version. Historical submissions from before Phase 24 have no saved paper link and keep the prior current-paper behavior.
6. Sign in as two different scanners. Each should see only their own rows and images in **My submissions**; semester and paper details should be shown in the list. Exam Controllers and Super Admins can use the shared list and Browse filters.

Built in Phase 24: curriculum-mapped exam creation/editing, semester-aware scanner exam selection, a separate My submissions entry, and an exact question-paper-version link saved and used for each new submission.

Not built in Phase 24: the separate CSE (AI & DS) 2026-admission program, a regulation or admission-year selector, uncoded elective placeholders, exams spanning multiple branches, inferring any metadata from answer-script images, or later Module 6 and onward features.

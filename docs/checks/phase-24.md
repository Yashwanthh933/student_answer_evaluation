## Check

No additional software, API key, or database is needed beyond the **Run** setup above. The app reads branch, year, and semester choices from `config/reference-data.json` and regulation-specific subject/course mappings from `config/subject-catalog.json`. The catalog contains 459 R25 offerings across the nine app branches and 55 R23 offerings for CSE. R23 mappings were taken from the coded rows in the official [MITS R23 CSE syllabus](https://mits.ac.in/public/uploads/ugc/2024%20Admitted%20Batch-B.Tech-R23-CSE.pdf); uncoded elective placeholders are omitted.

Each catalog offering uses this shape:

```json
{
  "offerings": [
    {
      "id": "unique-offering-id",
      "regulation": "R25",
      "branch": "CSE",
      "year": 2,
      "semester": 1,
      "subjectName": "official subject name",
      "courseCode": "official course code"
    }
  ]
}
```

Use one row for each regulation/branch/year/semester subject mapping. A common subject in another branch or semester gets another row and can have a different course code. The catalog uses the CSE (DS) syllabus for the app's **Data Science** branch under R25. The separate CSE (AI & DS) PDF is for a 2026-admission program not represented in the requested branch list, so it was not mixed into Data Science. R23 mappings currently cover CSE only. Year 3 and 4 syllabus tables are labeled tentative in the R25 PDFs and are included as printed. If you edit the catalog, reload the Exams page to read it.

1. Sign in as an Exam Controller and open **Exams**. Confirm the examination type choices are **Mid Term 1**, **Mid Term 2**, and **End Semester**, and regulations are **R23** and **R25**; R25 is initially selected to preserve the previous default. Create an R25 exam for a non-CSE branch and an R23 exam for CSE. R25 still exposes all 459 existing offerings across all nine branches; R23 exposes only its 55 coded CSE offerings. For each regulation, the Subject list shows all mappings while any branch/year/semester choice is unset. After all three are selected it shows only that combination. Choose a subject and confirm its course code fills automatically and cannot be edited. Choose a subject from the unfiltered list and confirm its branch, year, and semester are filled. API requests with a missing type or a mismatched mapping/regulation/branch/year/semester should be refused.
2. Confirm existing exams still display. Migration assigns existing exams to R25, recognizes the three known type labels, and retains other historical names as legacy types. Older exams without a catalog mapping show their semester as unspecified and can still have their date and status edited without receiving invented values. Under Phase 25, only the Exam Controller can open or edit **Exams**.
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

Built in Phase 24 and its regulation/catalog extension: predefined exam types, R23/R25 exam regulation selection, 55 R23 CSE mappings, curriculum-mapped exam creation/editing, semester-aware scanner exam selection, a separate My submissions entry, and an exact question-paper-version link saved and used for each new submission.

Not built: R23 mappings for branches other than CSE, the separate CSE (AI & DS) 2026-admission program, uncoded elective placeholders, exams spanning multiple branches, inferring any metadata from answer-script images, or later Module 6 and onward features.

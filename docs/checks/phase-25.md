## Check

No additional software, API key, or database migration is needed. Start PostgreSQL and the app as described in **Run**. Existing users and saved submissions/results stay in the same database.

1. Sign in as `super_admin`. Open `/exams.html`, `/question-paper.html`, and `/rubric.html` directly. Each must return **403 Forbidden**. The same pages and their management APIs must work for `EXAM_CONTROLLER`.
2. As Super Admin, open **All submissions**. Each row should show the scanner who submitted it, the latest provider/model used for marking (or **Not evaluated**), and an expandable list of ordered page previews. The Super Admin review page shows existing readings and marks but has no actions to start another run.
3. As Exam Controller, open **All submissions** and inspect ordered page images and evaluator model. Open **Read and mark scripts**, read a submission, and start both no-rubric and rubric marking. The role must not open `/users.html` or `/settings.html`.
4. Sign in as two scanners. Each can open their own page images. Copy a page-image URL from scanner A and open it as scanner B; it should return **404**.
5. As Super Admin, open **Manage users**. Confirm last-login timestamps and **Recent account activity** are visible. On **Model settings**, confirm JVM uptime, heap use/limit, and available processors refresh every 15 seconds. Open **System health** and confirm application and PostgreSQL status.
6. On a submission with previous marking runs, confirm the evaluator column reports the most recent run's provider and model. A submission with no marking run should say **Not evaluated**.

Built in Phase 25: role-separated exam setup, all-submission review and page previews, latest AI evaluator display, recent account-management activity, basic runtime monitoring, Examination Controller manual reading and rubric/no-rubric marking, and read-only Super Admin access to saved AI results.

Not built in Phase 25: human evaluator accounts or assignments, automatic processing, performance history or request-level latency/throughput metrics, and a complete audit trail for every application event. Runtime monitoring shows current JVM values; system health reports the application and PostgreSQL only.

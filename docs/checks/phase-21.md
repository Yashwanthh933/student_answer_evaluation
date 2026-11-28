## Check

No additional software is needed. Start PostgreSQL and run the app using the **Run** setup above. Flyway links existing submission owners to their user IDs; existing submissions remain attached to the closed `Unassigned (before Module 5)` exam.

1. Sign in as a scanner and open **Add answer-script pages**. Before adding pages, choose an open exam. The choice should show its name, subject, branch, and year. Add and submit pages; the receipt should name the chosen exam. Open **View submitted scripts** and confirm the submission displays the exam label.
2. To check closure enforcement, open the scanner page, choose an open exam, and add a page. In a separate Exam Controller session, close that exam. Return to the already-open scanner page and submit. The server should refuse the request (HTTP 409); no submission is created for the closed exam. If another exam is open, select it and submit the queued pages there.
3. Open older submissions as the scanner that owned them before this phase. Their pages should still load, and the exam label should be `Unassigned (before Module 5)`. To inspect the migrated owner and exam links:

   ```sh
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT s.id, e.name AS exam, u.username AS scanner, COUNT(p.id) AS pages FROM answer_submissions s JOIN exams e ON e.id = s.exam_id JOIN users u ON u.id = s.scanner_user_id LEFT JOIN answer_pages p ON p.submission_id = s.id GROUP BY s.id, e.name, u.username ORDER BY s.created_at DESC LIMIT 20;"
   ```

## Boundaries

Built: scanners choose an open exam before adding pages; each submission stores the exam ID and scanner user ID; “My submissions” shows the exam label; the server rechecks exam status at submission time; existing submission owners are migrated by username to user IDs.

Not built in Phase 21: browse/filter views, student identity or roll-number reading, automatic processing, cloud storage, or later Module 5 phases.

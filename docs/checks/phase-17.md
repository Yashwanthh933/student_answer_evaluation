## Check

Set all three demo password environment variables before the first startup against an empty database. To check the one-time bootstrap without affecting your existing data, create a fresh local database and point the app to it:

```sh
createdb --owner=answer_app answer_scripts_phase17
```

In the **Run** environment block, use `export DB_URL=jdbc:postgresql://localhost:5432/answer_scripts_phase17` in place of its default database URL line. Then start the app. Flyway migrates the old Spring Security account tables and keeps existing usernames referenced by submissions.

1. On the fresh database, sign in as `scanner`, `paper_uploader`, and `super_admin` with their corresponding `DEMO_*_PASSWORD` values. Each should reach the same page as before; `paper_uploader` is now the **EXAM_CONTROLLER** role and reaches the existing question-paper page. Startup logs warn that the accounts are development accounts.
2. Restart the app with the same database. Confirm the users are not duplicated and their passwords remain unchanged:

   ```sh
   psql -h localhost -U answer_app -d answer_scripts_phase17 -c "SELECT id, username, display_name, role, enabled, must_change_password, created_by, created_at, last_login_at FROM users ORDER BY username;"
   ```

   There should be at most one row for each username, with roles `SCANNER`, `EXAM_CONTROLLER`, and `SUPER_ADMIN`.
3. Confirm the code no longer uses `InMemoryUserDetailsManager`:

   ```sh
   rg "InMemoryUserDetailsManager" src/main/java
   ```

   It should return no matches.
4. Try an incorrect password for one account. Login should be rejected.
5. If checking an existing database, confirm a submission still has its original scanner username and that `paper_uploader` now has role `EXAM_CONTROLLER`:

   ```sh
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT username, role FROM users ORDER BY username;"
   psql -h localhost -U answer_app -d answer_scripts -c "SELECT u.username, COUNT(*) FROM answer_submissions s JOIN users u ON u.id = s.scanner_user_id GROUP BY u.username ORDER BY u.username;"
   ```

## Boundaries

Built: a database-backed user lookup, BCrypt password hashes, a one-time development account bootstrap for an empty users table, login timestamps, and the `EXAM_CONTROLLER` role migration while preserving existing submission ownership references.

Not built in Phase 17: user management screens or account changes, exam creation, per-exam papers or rubrics, scanner exam selection, student lists, background processing, or Phase 18 features.

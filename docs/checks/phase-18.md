## Check

No new software or API key is needed. Start PostgreSQL and run the app using the **Run** setup above. Flyway creates the user-management audit table on startup. Sign in as `super_admin` and open **Manage users** from Model settings.

1. Create a scanner with a password of at least 10 characters. Sign in as that scanner in a separate private browser session. The login should take the user to **Change password** before allowing other pages. Enter the initial password and a new password; after changing it, sign in with the new password.
2. From the Super Admin session, disable that scanner. Its next request in the existing session should send it back to login, and a new login with its password should be refused.
3. Enable the scanner again, reset its password to a new temporary password, then sign in with the temporary password. The user should be required to change it before continuing; the temporary password works for that change, then the replacement password works at login.
4. If the database has only one enabled Super Admin, try to disable that account. The app should refuse and keep it enabled.
5. Sign in as a scanner and as `paper_uploader` (the Exam Controller). Each should be refused access to `http://localhost:8080/users.html` and `/api/users`.

Successful user creation, enable/disable, password reset, and password change are recorded in `user_management_audit`. To inspect recent entries:

```sh
psql -h localhost -U answer_app -d answer_scripts -c "SELECT actor_user_id, action, target_username, created_at FROM user_management_audit ORDER BY created_at DESC LIMIT 20;"
```

## Boundaries

Built: a Super Admin user list and create/enable/disable/reset actions, forced password changes for initial and reset passwords, a change-password page for all roles, immediate disabled-session checks, and a small user-management audit table.

Not built in Phase 18: exam creation, question papers or rubrics attached to exams, scanner exam selection, student lists, password reset by email, self-signup, single sign-on, or Phase 19 features.

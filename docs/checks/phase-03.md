## Check

On the scanner page, add one JPEG or PNG image up to 15 MB and select **Submit all pages**. The page should show the new submission ID.

From the project folder, check that a server-named image was saved:

```sh
find storage -maxdepth 1 -type f -print
```

In another Terminal window, enter the `answer_app` database password and query the submission/page rows:

```sh
read -s PGPASSWORD
export PGPASSWORD
echo
psql -h localhost -U answer_app -d answer_scripts -c "SELECT s.id AS submission_id, p.id AS page_id, p.stored_filename, p.content_type, p.uploaded_at FROM answer_submissions s JOIN answer_pages p ON p.submission_id = s.id ORDER BY p.uploaded_at DESC LIMIT 5;"
unset PGPASSWORD
```

The `stored_filename` value should match a file in `storage/`. A one-image submission has page number 1.

## Phase 3 build and bootstrap checks

From the project root, build the application from Maven. This must install the frontend from its lockfile, typecheck and build it, then include `static/app` in the packaged application:

```sh
mvn -DskipTests package
jar tf target/answer-script-app-0.1.0-SNAPSHOT.jar | rg 'BOOT-INF/classes/static/app/index.html'
```

Check that the development bootstrap is not registered by default and is registered for `dev` and `local`:

```sh
mvn -q -Dtest=DevelopmentUserBootstrapProfileTest test
```

For a local run, set `SPRING_PROFILES_ACTIVE=local` and the demo passwords listed in README. Without `dev` or `local`, starting with an empty users table must not create demo accounts.

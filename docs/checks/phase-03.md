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

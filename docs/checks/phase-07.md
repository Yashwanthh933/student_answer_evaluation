## Check

Open the health page and select **Exam Controller sign in**. Log in with username `paper_uploader` and the password set in `DEMO_UPLOADER_PASSWORD`. Select a PDF up to 15 MB and choose **Upload PDF**. The page should show a paper ID.

From the project folder, confirm the server-named PDF exists and the database row was recorded:

```sh
find storage -maxdepth 1 -type f -name '*.pdf' -print
psql -h localhost -U answer_app -d answer_scripts -c "SELECT id, stored_filename, content_type, uploaded_at FROM question_papers ORDER BY uploaded_at DESC LIMIT 5;"
```

New uploads retain a sanitized basename for display in later selection lists; the PDF itself still uses a server-generated stored name. Older rows display the generated name because their original names were not recorded.

In a separate browser session, sign in as `scanner` and open `/question-paper.html`. The scanner should receive **403 Forbidden**. A scanner must not be able to upload a question paper.

## Boundaries

Built: a separate seeded uploader account, PDF signature and size validation, server-named local storage, and a database record for each uploaded paper.

Not built: question-paper listing or fetching in the app, PDF extraction or processing, uploader account management, image conversion, or cloud storage.

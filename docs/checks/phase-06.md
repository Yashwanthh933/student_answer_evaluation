## Check

Sign in as `scanner`, open **View submitted scripts** from the upload page, and confirm your submissions appear newest first with each script's pages numbered in ascending order. If the list is empty, submit an image from the Mac upload page first. Select each thumbnail to open its full image. The page-image API and its page-preview data route require the scanner role and only return submissions owned by that scanner. Phase 22 later adds the shared, role-scoped submissions list.

## Boundaries

Built: list the signed-in scanner's submissions and their pages in saved order, then fetch each stored image through the storage interface.

Not built in Phase 6: page retake/delete, access to another scanner's submissions, image extraction or processing, question-paper upload/login, image conversion, or cloud storage.

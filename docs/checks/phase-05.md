## Check

Keep the app running as described in **Run**. Connect your phone to the same non-guest Wi-Fi network as the Mac. On macOS, get the Wi-Fi IP with:

```sh
ipconfig getifaddr en0
```

Replace `MAC-IP` in `http://MAC-IP:8080/` with the address printed by that command, without angle brackets. For example, if it prints `192.168.1.20`, open `http://192.168.1.20:8080/` on the phone. A USB cable alone does not forward the Mac's web server to the iPhone.

Sign in as `scanner`. Set **Insert at page number** to `1`, tap **Capture page with camera**, and take the first page. Capture two more pages, leaving the position at the next number each time. The queue should show three thumbnails numbered `Page 1`, `Page 2`, and `Page 3`. Select **Submit all pages**.

Use the submission ID shown on the phone to check the database from the project folder:

```sh
psql -h localhost -U answer_app -d answer_scripts -c "SELECT page_number, stored_filename FROM answer_pages WHERE submission_id = 'PASTE_SUBMISSION_ID_HERE' ORDER BY page_number;"
```

The result should list page numbers `1`, `2`, `3`. If the phone browser does not open the camera directly, its file chooser can still select an image; camera capture depends on browser support for the standard capture input.

If upload fails, the page displays the server message and HTTP status. Check the app terminal for the corresponding request error; that status and message identify the cause.

The app listens on all Mac network interfaces at port `8080`. Confirm that with `lsof -nP -iTCP:8080 -sTCP:LISTEN`; the listener should show `*:8080`. If the phone still cannot connect, check that macOS Firewall allows incoming connections for Java and that the Wi-Fi router does not isolate devices on the network.

## Boundaries

Built: phone camera capture into the existing queue, with the same explicit numbering, insertion, preview, and upload behavior as Phase 4.

Not built in Phase 5: camera-based image processing, page retake/delete, question-paper upload/login, image conversion, or cloud storage.

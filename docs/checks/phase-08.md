## Check

The model catalog is `src/main/resources/models.json`. The app checks whether each provider key is present in the environment; it never displays or stores the key. To make a model selectable, complete the **Run** setup above, then set that provider's key in the same Terminal window before `mvn spring-boot:run`. For example, add these lines after the demo passwords and before starting the app to enable OpenAI:

```sh
read -s OPENAI_API_KEY
export OPENAI_API_KEY
echo
mvn spring-boot:run
```

Use `GEMINI_API_KEY` for Google or `ANTHROPIC_API_KEY` for Anthropic instead. You do not need to install an additional package or provide a key to run the settings page; without a key, that model is marked unavailable. Keep API keys in the Terminal environment and do not paste them into the app or commit them.

1. Open [http://localhost:8080/](http://localhost:8080/) and select **Super Admin sign in**. Log in with username `super_admin` and the password set in `DEMO_SUPER_ADMIN_PASSWORD`.
2. Select any model marked **Present**, then save. The page should show the saved selection.
3. Stop the app with `Control-C`, start it again with the same environment variables, sign in as `super_admin`, and confirm the same model remains selected.
4. In a separate private browser window, sign in as `scanner` and open [http://localhost:8080/settings.html](http://localhost:8080/settings.html). The request should be refused with **403 Forbidden**.
5. Remove one provider key from the environment and restart the app. That model should show **Missing — unavailable** and its option should be disabled. For example, run `unset OPENAI_API_KEY` before `mvn spring-boot:run` to check the OpenAI entry.

## Boundaries

Built: a seeded Super Admin login, a role-protected model settings page, a file-based model catalog, environment-variable key-presence checks, and a database-persisted model selection.

Not built in Phase 8: sending pages to a model, transcription, submission review pages for the Super Admin, OCR or metadata extraction, question-paper reading, model comparison or scoring, cloud storage, or image conversion.

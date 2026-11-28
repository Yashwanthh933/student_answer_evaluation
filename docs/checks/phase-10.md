## Check

Set keys for both models you plan to use in the same Terminal environment before starting the app. No additional package is needed. For example, to use OpenAI and Google:

```sh
read -s OPENAI_API_KEY
export OPENAI_API_KEY
echo
read -s GEMINI_API_KEY
export GEMINI_API_KEY
echo
mvn spring-boot:run
```

1. Sign in as the Examination Controller and open **Read and mark scripts**, select the same submission used in Phase 9, and press **Read pages** with model A selected. Confirm the result identifies model A.
2. In a separate Super Admin session, open **Model settings**, select model B, and save. Return to the Examination Controller session, select the same submission, and press **Read pages** again.
3. Confirm the latest result shows model B. Under **Previous readings**, open model A's earlier result and confirm it appears by itself.

## Boundaries

Built: a newest-first list of saved runs for each submission; the latest result opens by default, and an older result can be opened by itself.

Not built in Phase 10: side-by-side result comparisons, scores, rankings, or Phase 11 features.

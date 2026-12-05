# Shared module

Pure Kotlin Multiplatform used by the apps **and** the server: domain models, API types (`api/`), validation, objective scoring (`scoring/`).

## Rules

1. **No platform or framework code.** No Compose, Ktor, Android, JDBC, Supabase, or `expect/actual`. If it needs one, it belongs in `composeApp` or `server`.
2. **API types are a public contract.** They are `@Serializable` data classes. Change them **additively** (new fields have a default, nothing is renamed or removed) because installed apps are older than the server. A breaking change needs a new `/v2` route instead.
3. **A type that goes to the client never holds an answer key, explanation or transcript before the learner has answered.** Learner-facing and review types are separate classes (`ListeningQuestion` vs `QuestionReview`).
4. **Scoring is deterministic and has tests.** Every scorer has a unit test for each engine type and the edge cases (empty answer, extra words, case, punctuation). The server's score is the only one that counts; the apps may use the same code for instant feedback.
5. **No secrets, no environment, no clock reads hidden inside functions.** Pass the time in so it can be tested.

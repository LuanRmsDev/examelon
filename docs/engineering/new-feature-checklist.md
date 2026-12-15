# Planning a new feature: the checklist

Read this before you design a feature and again before you call it done. Each item exists because something went wrong, or was missing, when an earlier feature shipped; the cause is in brackets. Items that do not apply are crossed out in the plan with one line saying why, not skipped silently.

The architecture lives in `composeApp/CLAUDE.md`, `server/CLAUDE.md` and `shared/CLAUDE.md`; the security rules in `server/CLAUDE.md`. This file is about **what to think of**, not how to code it.

## 1. Product fit

- [ ] It follows the non-negotiables in `docs/README.md` (skill-first navigation, optional target exam, original or licensed content, scores are estimates, AI behind interfaces, recordings are personal data).
- [ ] It traces to a requirement id in `docs/03-functional-requirements.md`, or the plan adds one.
- [ ] The exams it serves are named (exam codes in `docs/02`), and content is tagged by exam, not split per exam.
- [ ] Content is original or licensed (allow-list in `docs/11-listening-plan.md`: public domain, CC0, CC BY). Anything made with a tool whose licence forbids shipping (the macOS voices, for example) is marked **development only** in the plan, with the step that replaces it.

## 2. Content and its administration

If the feature has content (exercises, clips, tests, questions), the people who run the product must be able to manage it without a developer. [Listening shipped API-only; the dashboard had no screen for it, and Swagger's file picker could not upload the bundle.]

- [ ] **A dashboard screen** (a card on the Features hub) that lists the content with its status, previews it (audio player, transcript, questions with keys), and lets an admin **create, edit, change status and delete** it. Plan the screen in the same feature, not as a later one.
- [ ] **A status workflow**: new content starts as `draft`; learners only see `published`; `retired` hides without deleting. Publishing checks what it depends on (a test needs published recordings).
- [ ] **Delete rules** that respect history: refuse while something uses the item or learners have answered or taken it; offer retire instead; ask to type the id.
- [ ] **One quality gate** shared by every way in (import, editor, loader task), so the editor cannot save what the import refuses. Length caps and allowed values live there.
- [ ] **A bulk path** for authored content: a bundle format plus an import endpoint, idempotent by id (importing again updates). The text is the source of truth and is kept in git (`content/<feature>/`); generated audio is not.
- [ ] **Automation access** when Claude or a script must load content: a narrowly scoped, expiring token stored only as a hash (see `LISTENING_IMPORT_TOKEN_SHA256`), never a password or a service key.
- [ ] **No empty first run.** Ship seed content with the feature, or make the empty state say what to do. [Listening opened with "nothing in the database".]
- [ ] **A human review step** for answer keys and explanations before publishing. A wrong key hurts a learner who trusts it.
- [ ] Audit-log actions for every change, added to the dashboard's audit filter.

## 3. Data

- [ ] Forward-only Flyway migration; never edit one that has run in production. Do not alter Flyway's own history table inside a migration (it holds a lock; do it after migrate).
- [ ] Every new `public` table: row level security in `db/migration-postgres/`, in the next version after the table's (a version number can be used only once across `migration` and `migration-postgres`; a test checks it).
- [ ] Learner data: add its delete to `delete_own_account` in the same transaction.
- [ ] Look at the foreign keys before you write delete or edit features: attempts point at tests, answers at questions, so those rows cannot simply be removed.
- [ ] Ids from clients match a strict pattern; one record's id cannot be taken over by another's save.
- [ ] H2 (tests) and Postgres (production) differ. Anything beyond plain SQL needs a check against Postgres, or a line in the PR saying it was not checked.

## 4. Backend

- [ ] Layered as in `server/CLAUDE.md`: thin routes, a service for the rules, a repository port, adapters.
- [ ] DTOs from `shared/`, additive changes only (old apps are in the wild).
- [ ] Every body, list and string has a maximum size in code, and **the proxy limit in `deploy/Caddyfile` allows it** (uploads need their own larger limit). [The import needed 60 MB; the editor 10 MB.]
- [ ] Uploads: check real format by bytes, build the storage key on the server, fixed content type, delete the old object when replaced.
- [ ] Rate limit anything that costs CPU, money or writes rows.
- [ ] **CORS and methods.** A browser sends `Origin` on its own PUT, PATCH and DELETE. The CORS plugin must allow the methods the feature uses. [The editor's saves failed with a 403 and a log line about headers already completed.]
- [ ] New settings: read once at startup, fail fast or switch the feature off visibly; add the variable to `.github/workflows/backend.yml` (the file that writes the server's `.env`), or it never reaches the server.
- [ ] OpenAPI (`server/feature/admin/src/main/resources/admin/openapi.yaml`) describes every admin endpoint; `docs/engineering/security-review.md` has a row for each public route, table, upload or new service.

## 5. Client (Android, iOS, web)

- [ ] MVI with the multiplatform ViewModel; Koin for dependencies; one `ApiClient`.
- [ ] A route in `navigation/Routes.kt`, an entry in the graph, **and a readable web address in `navigation/WebAddress.kt`** (`#/listen-repeat`, not a class name).
- [ ] Survives rotation and resize without losing state or restarting (Android handles `configChanges`; test with the app mid-task, on a foldable if possible).
- [ ] Loading, empty, error and offline states are designed, not left as a blank screen. Errors are State.
- [ ] Works on all three platforms. Web: no `innerHTML`, JS interop only in `*.wasmJs.kt` with fixed strings, watch the Wasm size.
- [ ] Copy and look follow `design-system/CLAUDE.md`; strings are external.

## 6. Deploy and operations

- [ ] Say what merging does: the backend deploys on a push to `main`, the web app too. The dashboard is served by the backend.
- [ ] List what only the owner can do (a GitHub secret or variable, a Supabase setting, loading content) and give the exact command.
- [ ] CI stays within limits: no build artifacts (quota), no unpinned toolchain bumps that Android Studio cannot open (AGP is pinned and ignored by Dependabot).
- [ ] After deploy, verify against the real service when possible, and say plainly what was not verified.

## 7. Tests

- [ ] A route test per endpoint, including **401 without a token**, validation, the happy path and the rate limit.
- [ ] Tests mimic the browser: send the `Origin` header, the CSRF header, a real multipart body. [Tests that skipped `Origin` passed while production failed.]
- [ ] A test that fails on the old code, when fixing a bug. [The `build` lambda shadowing in the shared client dropped every request body.]
- [ ] Front-end code that cannot be unit-tested gets a smoke run in headless Chrome against a mock API, and the PR says so.
- [ ] Web screens that depend on the browser (addresses, history) get a browser test in CI.

## 8. Pull request

- [ ] Remove unused imports; run `./gradlew :androidApp:lint`; run the tests of the areas you touched.
- [ ] The description says: what changed and why, what was **not** tested, what merging deploys, and what the owner must do next.
- [ ] Docs updated in the same PR (`CLAUDE.md` of the area, `operations.md`, `security-review.md`, the tool READMEs).
- [ ] One concern per PR; content-only PRs are labelled as such.

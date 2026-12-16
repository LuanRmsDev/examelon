# 14 — Plans, limits, placement test and progress (plan)

Status: **plan, steps 2 to 7 built (7 needs your accounts to go live), 2026-12-13**. Step 2: `subscriptions` table, `GET /v1/me/plan`, the dashboard page for plans (now the Users page: every learner, search, one learner in full, give or remove premium), the app's plan state and the Profile row. Step 3: `usage_counters` table, the free plan's daily limits enforced on the server (practice counts when a set or test is opened or an answer is recorded; the `test_started` counter is ready and is used by the placement test in step 5), `429 limit_reached`, "left today" in Profile. Step 4: `test_results` and `level_snapshots` tables, `LevelEstimator` in `shared/` (ladder estimate, overall from the core skills, one CEFR step per test), `ResultsService` (the only way a level changes) and `GET /v1/me/progress`. Step 5: the placement test (`POST /v1/placement/start` and `/submit`, `placement_sessions`; a ladder of A2 to C1 blocks in grammar, vocabulary, reading and listening, scored on the server; speaking and writing were not in it yet; v2 adds speaking, more listening, a timer per question and a stored review, see Decisions), the Home card that disappears after the test, the Profile rows. Step 6: the Progress screen (current level, a graph over time, the table behind it, the tests taken). Step 7 (payments, as far as it can go without your accounts): the RevenueCat webhook `POST /v1/billing/revenuecat` (secret, once per event, tested), `billing_events`, the paywall screen and `Purchases` (nothing can be bought yet); `docs/engineering/payments.md` lists what you do to switch it on. Steps 8 and 9 wait for things that do not exist yet (mock tests, the ad SDKs). Written to be read before the first line of code. The owner answered every open question on 2026-12-12 (listed under "Decisions already fixed"); nothing is left to decide before step 1.

Requirement ids: this plan fills `ONB-06` (diagnostic), `PRG-02`, `PRG-09`, `PRG-12`, `PRG-13`, `ACC-02`, `ACC-03`, `ACC-04`, `ACC-05`, `ACC-01` (deletion), and adds new ids (`ACC-07`…`ACC-11`, `ONB-11`, `PRG-14`, now in `docs/03`).

## What the owner asked for

1. Two plans: **free** and **premium**.
2. **Placement test.** Free: once. Premium: as many times as wanted. After the first one it disappears from Home; a premium user finds it again in Profile.
3. **Tests.** Free: at most one per day. Premium: unlimited.
4. **Practice exercises.** Premium: unlimited, except exercises that need speech processing (Listen & repeat, Speaking): about **30 a day** (later changed: premium has no caps for now, see below). Later, watching a rewarded ad may give extra attempts.
5. **Paying for premium in the app**, collecting only the information that payment needs.
6. **Saving results** of tests and the **level in each skill** (speaking, listening, reading, writing, grammar, vocabulary…).
7. A **progress graph** reachable from Profile: improvement over time and the results of the tests.

## Decisions already fixed by the owner

- The server decides what a user may do. The app only shows it.
- Premium also removes ads (`ads/Entitlements`, `docs/engineering/ads.md`).
- Ad rules stay in the app; extra speech attempts from ads come later and need the ad SDK first.
- **Levels change only from tests** (placement now, mock tests later), not from practice. Practice scores are still not stored.
- **A finished test keeps a review** (decided 2026-12-13): every question as asked, the learner's answer, the right answer, the explanation and, for speaking, the transcript and word results. Never recordings. Kept until the account is deleted (`test_reviews`). Practice answers are still not stored.
- **The placement test (v2, 2026-12-13):** at most 50 questions (8 grammar, 8 vocabulary, 8 reading, 16 listening, 4 speaking), a countdown per question (`PlacementTiming`), no going back, a level for speaking.
- **Fluency and pronunciation instead of speaking (2026-12-13, owner decision):** the placement test measures six skills: grammar, vocabulary, reading, listening, fluency and pronunciation. The speaking questions (listen and say it back) stay, since 2026-12-14 four of them, one per level, all in a generated voice, but report two levels, from `PronunciationScoring` and `FluencyScoring` in `shared/`; the server measures pace and pauses from the recording (the recording itself is still never stored). The old single `speaking` level stops counting once a test measures the new two, and fluency and pronunciation count towards the overall level. Next is disabled until a question is answered; the timer still moves on.
- **Half generated voices, half real (2026-12-13, owner decision):** learners are used to generated voices, so the placement test takes half of its listening and speaking questions from clips whose voice is *synthetic* and half from *human* ones (`clips.voice`, migration V29, default human; the 200 bundled Common Voice clips are all human). A listening block takes 2 + 2 items from a set that has both, a speaking level takes 1 + 1 clips. **Needs content:** upload generated-voice clips (Voice = Generated in the Listen & repeat page) and listening sets whose items use them; until then the test is all real voices.
- **Free users: unlimited practice** (owner decision 2026-12-15; it was 30 exercises a day, speech-processed ones included). The 1 test a day and 1 placement test stay. `PlanRules.FREE.practicePerDay` is `null`, so a practice start is not counted. The three free limits (tests a day, practice a day, placement tests in total) are set in the admin dashboard under **Plan limits** (table `plan_settings`, audited as `plan.limits`); the code's `PlanRules.FREE` is only the default until the first save. A change reaches learners within 15 seconds. **Premium: no caps at all for now** (a speech cap can be added later if the cost of speech scoring requires it).
- **The day resets at 00:00 UTC** for every limit. The app shows the reset in the user's local time.
- **Payments: RevenueCat** for Google Play and the App Store, with **Stripe** for the web, and our own `subscription` table as the source of truth.
- **A test counts when it starts** (refunded if the server fails).

## Storage boundary (needs the owner's confirmation)

Until now the rule was: **store no learner attempts, answers, scores or usage** (decided 2026-12-11). This request needs some of that, so the rule must be rewritten, not bent. Proposed new rule:

| Stored | Why | Not stored |
| --- | --- | --- |
| **Test results**: date, test kind, overall and per-skill score and CEFR level, duration | Results history, graph | Individual answers, written texts, transcripts, recordings |
| **Level snapshots**: a row each time a level changes | Level history (`PRG-13`), graph | — |
| **Daily counters**: how many tests and speech-processed attempts today, per user | The limits cannot be enforced without them | What was practiced, scores of practice, content |
| **Subscription state**: plan, store, status, renewal date, provider customer id | Premium | Card numbers (never touch our servers) |

- `recordAttempts` stays off for exercises, listening and speaking. Practice scores are still not saved.
- **Decided: levels change only from tests.** `docs/05` also lets practice move levels, which would need per-skill evidence from practice. That stays out until the owner makes a separate storage decision (what evidence to keep, for how long).
- Every new table goes into `delete_own_account` in the same migration, and the privacy text is updated before release.

## Rules per plan

All numbers live in one place on the server (`PlanLimits`, a constants object first, a settings table later) so changing a limit is one line.

| Rule | Free | Premium |
| --- | --- | --- |
| Placement test | 1 in total | Unlimited, from Profile |
| Tests (placement counts as one) | 1 per day | Unlimited |
| Practice exercises in total, any kind (Grammar, Vocabulary, Reading, Writing, Listening, Listen & write, Read & write, Listen & repeat, Speaking) | ~~30 per day~~ **Unlimited** (since 2026-12-15) | Unlimited |
| Ads | Yes | None |
| Extra attempts from a rewarded ad | Later | Not needed |

- **Decided: free practice.** Unlimited for free users since 2026-12-15 (it was 30 a day). An "exercise" is one set or one clip started (a set of questions counts once, not per question).
- **Decided: premium has no caps** for now, speech-processed practice included. The `speech_attempt` metric and the rewarded-ad credits are kept in the design so a speech cap can be switched on later without a rewrite.
- **Decided: a test counts when it starts**, so quitting and restarting is not a loophole; it is refunded automatically if the server fails to build the test.
- **Decided: the day resets at 00:00 UTC**, and the app says the local time ("resets at 9 pm"). A per-user time zone is friendlier but easy to game from the client.
- The placement test counts toward the free daily test and is separately limited to once.

## Design

### Server

New feature packages in `server/`, layered as in `server/CLAUDE.md`:

| Package | What it does |
| --- | --- |
| `plan/` | `GET /v1/me/plan` returns plan, limits, today's usage and whether the placement test is done. `PlanService` decides "premium now?" from the subscription row. A manual grant (admin) and a store or card subscription both write the same row. |
| `limits/` | `UsageService.consume(user, metric)`: one atomic statement, `INSERT … ON CONFLICT DO UPDATE SET count = count + 1 WHERE count < :limit RETURNING count`, so two parallel requests cannot pass the cap. Metrics: `test_started`, `practice_started` (the free cap of 30), `speech_attempt` (counted but not capped for now, ready for a premium speech cap or for rewarded-ad credits). Over the cap: `429` with `{error: "limit_reached", metric, resetsAt}`. |
| `results/` | `test_result` and `level_snapshot`, written when a test is submitted. `LevelEstimator` is pure Kotlin in `shared/` (rules of `docs/05`: CEFR bands, provisional status; the level of a skill is averaged over the newest placement test and the newest test of each exam, in `ResultsService`), unit tested. |
| `placement/` | Builds a placement session from existing content and engines, scores it, calls `results/`. |
| `billing/` | Webhooks from the payment provider (public routes, signature verified), writes `subscription`. |

Tables (forward-only migration, row level security, delete-account in the same version):

- `subscription(user_id pk, plan, source[store|stripe|admin], status, current_period_end, provider_customer_id, updated_at)`
- `usage_counter(user_id, metric, day, count, pk(user_id, metric, day))`
- `test_result(id, user_id, kind[placement|mock], test_id, taken_at, overall_cefr, overall_score, per_skill jsonb, duration_sec)`
- `level_snapshot(id, user_id, changed_at, overall_cefr, per_skill jsonb)`
- Later: `usage_bonus(user_id, metric, day, extra)` for rewarded ads.

All of these are read and written with the user id from the verified token, never from a request. Counters older than 7 days can be deleted by a nightly task.

### Premium means the same thing on every platform

A user pays on Android and uses the web. So entitlement lives on the server, keyed by the Supabase user id, and every client asks `GET /v1/me/plan`. The app caches the answer; when it cannot get one it treats the user as **free for limits** (the server still enforces) and shows **no ads** until the answer arrives, so a premium user is never shown an ad by mistake.

### Payments

The stores require their own billing for digital subscriptions inside the apps: **Google Play Billing** on Android, **Apple in-app purchase** on iOS. On the web a card processor (**Stripe**) is allowed and cheaper. `docs/01` already says this.

- **Decided: RevenueCat.** Direct integration would mean three server integrations (Play Developer API, App Store Server API, Stripe webhooks), receipt verification, renewals, grace periods, refunds and restore, each a security surface. RevenueCat wraps the two stores plus Stripe behind one SDK and one webhook, and has a free tier at the start (check its current terms and fees before committing). The Supabase user id is the app user id, and our own `subscription` row is fed by its webhook, so the rest of the system never depends on it.
- **What we collect to allow a payment:** almost nothing. The store handles the card, the buyer's identity and the receipt; the web checkout is a **hosted Stripe Checkout page**, so card data never reaches Examelon. We keep the user id, the plan, the status and the renewal date. The e-mail we already hold is enough for receipts. Do not ask for an address, a phone number or a tax number until a rule requires it.
- **Brazil.** A seller in Brazil may need to issue invoices (nota fiscal) or collect a tax id for some sales. Ask an accountant before the first charge; this plan does not give tax advice.
- **Webhooks are public routes.** Each needs a row in `docs/engineering/security-review.md`, signature or shared-secret verification, idempotency by event id, a size limit and a rate limit, and a test that an unsigned call is refused.
- **Paywall and restore.** The design handoff lists a Paywall screen (plan comparison, limits, **restore purchases**). Apple requires restore. Check `design-system/design-spec.md` first; build to it.
- **Cancelling.** The server cannot cancel an Apple or Google subscription. Before account deletion, tell a subscriber to cancel in the store, and keep what accounting law requires.

### Placement test (the biggest part)

Today **no placement test exists**: Home's "Start placement" opens the Coming soon dialog. Mock tests do not exist either.

- A test is a **server-built session** of tasks taken from the engines that already exist: Listening, Reading, Grammar, Vocabulary, Writing (rules-based scoring), speaking through the Listen & repeat scorer. Items are tagged by CEFR level.
- First version is **staged**, not fully adaptive: a short routing stage at B1, then a harder or easier stage per skill, about 15–20 minutes as `ONB-06` says. A full adaptive engine (`SIM-04`) comes later.
- Results are an estimate with status **Provisional** (`docs/05`), never an official score.
- **Home:** the placement card shows only while the user has no placement result. **Profile:** a "Placement test" row; for a free user it opens the paywall, for premium it starts a new one.
- A timed section uses the existing exam components and the pinned-header layout; a closed app mid-test resumes or is marked abandoned (`SIM-11`).

### Progress graph

- `GET /v1/me/progress` returns test results and level snapshots, paginated and capped.
- A line chart in Compose (drawn on a canvas, no heavy library) of the overall level over time with a toggle for each skill, and a list of results under it. A table version is always available, because color is never the only signal (`design-system/README.md`) and screen readers need the numbers.
- The design spec has no progress screen: **ask for a design or approve a simple one before building** (design-system rule 9).
- Empty state: "Take the placement test to see your level", with the button.

### Admin dashboard

The checklist asks for an admin screen in the same feature:

- **Users and plans:** find a user, see plan, source and renewal date, **grant or revoke premium by hand** (support, testing, gifts), with a reason and an audit-log entry.
- **Usage:** see today's counters and reset them for a user.
- **Limits:** read-only first (values from `PlanLimits`).
- **Results:** counts and the distribution of levels, no individual answers.

### Client

- `PlanRepository` and `PlanViewModel` (MVI), a real `Entitlements` replacing `NoEntitlements` in `di/AppModule.kt`.
- A shared way to show a limit: the `429` becomes State, shown as "You've used today's free test. Try again at 9 pm, or go Premium", with the paywall button. Never a blank screen.
- Counters shown where the limit applies: "7 of 30 speech attempts left today".
- New routes: Paywall, Progress, Placement; each with a readable web address in `navigation/WebAddress.kt`.

## Order of work (one concern per pull request)

1. **Decisions and docs.** The new requirement ids in `docs/03`, the rewritten storage rule, privacy text. Update the stored project rule.
2. **Plans and entitlements, no payments.** `subscription` table, `GET /v1/me/plan`, admin grant and revoke, the real `Entitlements`, a "Plan" row in Profile. Premium can be granted by hand, so everything after can be tested without a payment provider.
3. **Usage limits.** `usage_counter`, `UsageService`, enforcement on Listen & repeat scoring and Speaking, `429` handling and the "left today" label in the client.
4. **Results and levels.** `test_result`, `level_snapshot`, `LevelEstimator` in `shared/` with tests.
5. **Placement test.** Session building, scoring, the flow, Home hiding the card, the Profile row, the once-for-free and once-per-day rules.
6. **Progress screen.**
7. **Payments.** Provider account, webhook, paywall, restore, store listings and subscription products, web checkout, tax questions.
8. **Mock tests** reuse step 3's `test_started` counter when they exist.
9. **Rewarded ads for extra attempts**, after the ad SDKs: server-side verification of the reward callback so a client cannot invent credits. Mobile only (AdSense has no rewarded format).

Steps 2–4 can ship before payments and change nothing visible for users beyond limits they can already hit.

## Checklist (`new-feature-checklist.md`)

| Item | Applies? |
| --- | --- |
| 1 Product fit, requirement ids | Yes; ids proposed below. Free-practice limits and the storage rule conflict with the earlier decisions until confirmed. |
| 2 Content administration | The content here is plans and entitlements, not exercises: the admin screen above covers it. Placement items come from existing content, no new import. No seed content needed: the empty states are written. |
| 3 Data | Yes: four tables, row level security, `delete_own_account`, no client-chosen ids, H2 and Postgres differences in the atomic counter statement to be checked on Postgres. |
| 4 Backend | Yes: layered packages, additive DTOs, size and rate limits, CORS methods for any `PUT`/`DELETE`, new settings (provider secrets) added to `.github/workflows/backend.yml`, OpenAPI for the admin endpoints, `security-review.md` rows for webhooks and each new table. |
| 5 Client | Yes: MVI, three routes with web addresses, loading, empty, error and offline states, design from the spec. |
| 6 Deploy | Migrations deploy with the backend. Owner tasks: provider account, store subscription products, webhook secret as a GitHub secret, tax setup. |
| 7 Tests | Route tests with 401, validation, limits and the rate limit; **a concurrency test for the counter**; webhook tests (bad signature, replay); `LevelEstimator` unit tests; ViewModel tests. |
| 8 Pull request | Per step above, with what was not tested and what the owner must do. |

## New requirement ids (added to `docs/03`)

- `ACC-07` Plan limits table: tests per day, speech-processed attempts per day, placement test count, per plan.
- `ACC-08` The server enforces every limit; the app shows usage and what resets when.
- `ACC-09` Premium granted by an administrator (support, gifts), audited.
- `ACC-10` Restore purchases, and a subscription that is valid on every platform of the same account.
- `ONB-11` The placement test is offered on Home until taken once, then only from Profile; free users once, premium users any number of times.
- `PRG-14` Test results history and a progress graph of overall and per-skill level, reachable from Profile.
- `ACC-11` Rewarded ads grant extra speech-processed attempts (Phase 4+, mobile only).

## Risks

- **The placement test is a product of its own** (content balance, routing, calibration). Calling its levels provisional and keeping the first version staged limits the risk.
- **Store rules.** Showing a web price or a link to pay outside the app inside the iOS or Android app is restricted; keep web checkout links out of the mobile apps unless the current store rules allow them.
- **Limits can feel punishing.** Show the count and the reset time everywhere, and never cut off a test or a recording midway: a limit applies when something *starts*.
- **Revoked premium mid-day.** The server rechecks on every limited action; the app's cached plan is only a display.

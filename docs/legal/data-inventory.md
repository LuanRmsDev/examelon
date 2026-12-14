# Data inventory (record of processing)

One row per kind of personal data. Satisfies LGPD Art. 37 and GDPR Art. 30. Update it in the same change that adds data. The table names are in `server/data/src/main/resources/db/migration-postgres`.

## Controller

Luan Ramos (an individual, no company yet), contact `privacy@examelon.app`, person in charge (*encarregado*): Luan Ramos. Processing is by one person; no staff have access other than the operator.

## What we hold

| Data | Where | Table or place | Purpose | Basis | Kept | Deleted by |
| --- | --- | --- | --- | --- | --- | --- |
| Email, password hash, timestamps, sessions | Supabase Auth | `auth.users`, `auth.sessions` | Account | Contract | Until deletion | `delete_own_account`, admin delete |
| Profile: native language, goals, target exam, daily minutes, year of birth, optional name, optional country | Supabase Postgres | `learner_profiles` | Personalization, age gate | Contract; consent for optional fields | Until deletion | `delete_own_account` |
| Test results (kind, date, level, score per skill, duration) | Postgres | `test_results` | Progress | Contract | Until deletion | `delete_own_account` |
| Level history | Postgres | `level_snapshots` | Progress | Contract | Until deletion | `delete_own_account` |
| Placement test review: questions, learner answers, right answers, explanations, speaking transcript and word results | Postgres | `test_reviews` | Learning review (decision 2026-12-13) | Contract | Until deletion | `delete_own_account` |
| Placement working data (which questions were handed out, speaking clips handed out, scored attempt) | Postgres | `placement_sessions`, `placement_speaking` | Anti-replay, scoring | Contract | 2 days | Purge job; `delete_own_account` |
| Daily usage counters (numbers only) | Postgres | `usage_counters` | Free-plan limits | Contract; legitimate interest | About a week | Purge job; `delete_own_account` |
| Plan: plan, source, status, end date | Postgres | `subscriptions` | Entitlements | Contract | Until deletion | `delete_own_account` |
| Payment event ids (no learner data) | Postgres | `billing_events` | Idempotent webhooks | Legitimate interest | 30 days | Purge job |
| Admin audit log: administrator actions with user ids only | Postgres | admin audit table | Security, accountability | Legitimate interest; legal obligation | Append-only; 24 months | Not deleted with the learner (it holds ids, not content) |
| Voice audio | Server memory (Whisper), temp file deleted in `finally` | none | Score speaking | Consent | Seconds | Automatic |
| Server logs (IP, time, route, status) | Oracle VM, Docker logs | `docker compose logs` | Security, debugging | Legitimate interest | 30 days at most | Rotation by size (`deploy/docker-compose.yml`) plus the monthly clean-up in `operations.md` |
| Session token and settings on the device | Browser local storage, app storage | n/a | Sign-in, preferences | Necessary | Until sign-out | User |
| Support emails | Gmail through Cloudflare Email Routing | Mailbox | Support, requests | Contract; legitimate interest | 24 months after the request closes | Manual |
| Authentication emails (address, message) | Resend | Resend logs | Send mail | Contract | Per Resend plan (check the retention setting in Resend) | Resend retention |
| Ad data (future) | AdMob / AdSense | Provider | Ads | Consent | Provider | Provider; consent withdrawal |
| Purchase state (future) | RevenueCat, Apple, Google, Stripe | Providers | Subscriptions | Contract; legal obligation (tax) | Provider and tax law | Providers; tax records stay |

**Not stored anywhere** (promised in the policy; guard with tests): recordings, practice answers, written texts, practice scores, practice transcripts. See `docs/engineering/security-review.md` rows 17 to 19 and the `recordAttempts` switch.

## Processors and the paperwork each needs

| Processor | Role | Agreement to accept or sign | Region |
| --- | --- | --- | --- |
| Supabase | Auth and database | Data Processing Addendum (dashboard > Legal) | AWS us-east-2 (Ohio, United States). For Brazilian and EU users this is an international transfer: accept the DPA, which includes the standard contractual clauses |
| Oracle Cloud | Compute | Oracle data processing agreement in the cloud services contract | Brazil East (São Paulo, `sa-saopaulo-1`): voice analysis and logs stay in Brazil |
| Cloudflare | Web, CDN, R2, email routing | Cloudflare DPA (self-serve, covers SCCs) | Global |
| Resend | Email | Resend DPA | US |
| RevenueCat | Subscriptions | RevenueCat DPA | US |
| Stripe | Web payments | Stripe Data Processing Agreement (automatic) | US/EU |
| Google AdMob / AdSense | Ads | Google's controller-controller terms; consent through UMP | US/global |
| Apple, Google Play | Stores | Their developer agreements; each is the seller of record for store purchases | n/a |

Keep a copy (PDF or link and date accepted) of each in a private folder. **Subprocessor list:** the processors table in the privacy page.

## International transfers

Supabase, Oracle and Cloudflare: check the region of your project and VM; if it is outside Brazil (and outside the EU for EU users) rely on the standard contractual clauses in each DPA. US providers: ask each for its Data Privacy Framework status.

## Impact assessment (short)

*Brazil RIPD / GDPR DPIA, kept for the day a regulator asks.*

- **What:** an app where learners, aged 13 and over, speak into the microphone and take tests, producing an estimated English level.
- **Risks:** (1) voice is sensitive and recordings could leak. (2) A minor's profile. (3) A wrong score taken as official. (4) A database leak exposes emails and test content. (5) Admin access abused.
- **Controls:** (1) not stored, processed in memory on our own server, no voiceprints, no third-party speech service. (2) year of birth only, no free text except an optional name, a minimum age, no profiling ads for minors (recommended). (3) the disclaimer on every result and the public page. (4) row level security on every table, no direct database access for apps, TLS, admin MFA, minimal data. (5) MFA, audit log, allow-list of administrator emails.
- **Residual risk:** low to medium. Revisit before adding: stored recordings, AI tutor with an outside model, mock-test rankings, school use, or lowering the age.

## When this changes

Add a row **before** you ship: a new table, an upload, a new processor or SDK, analytics, push notifications (device tokens), a model from a third party, stored recordings. Each also needs: the privacy page, the store forms, `security-review.md`, and, for new retention, the purge job.

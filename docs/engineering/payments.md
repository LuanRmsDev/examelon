# Payments (Premium)

What is built, and what you do to switch it on. The design is in `docs/14-plans-limits-and-progress-plan.md` ("Payments").

## How it works

```
App (Android, iOS, web)  --buys-->  Google Play / App Store / Stripe
                                        |
                                   RevenueCat (one SDK, one webhook)
                                        |  webhook: POST /v1/billing/revenuecat  (Authorization: Bearer <secret>)
                                        v
                          Examelon server: subscriptions table  <-- GET /v1/me/plan  <-- the apps
```

- The **server decides** who is Premium, from the `subscriptions` table. The apps only ask `GET /v1/me/plan`.
- RevenueCat's app user id is the learner's **Supabase user id**, so the same account is Premium on every platform.
- The webhook is the only way a purchase reaches the server. Rules and checks are in `security-review.md`, row 24.
- A grant made by hand in `/admin` → Users → the learner → Plan still works (gifts, support, testing). A purchase replaces it; an expiry never removes it.
- No card number, address or tax number ever reaches Examelon. The store or Stripe's hosted page collects what a payment needs.

## What is built

- The webhook (`server/.../billing/`), the `billing_events` table, tests for every rule.
- The paywall screen (`#/premium`): what Premium gives, the learner's own plan, "Subscribe" and "Restore purchases" (switched off).
- `Purchases` (`composeApp/.../billing/`): the one interface the app buys through. Today `NoPurchases`, so nothing can be bought.

## What you do to switch it on (needs your accounts)

1. **Accounts and fees.** Google Play Console (one-time fee), Apple Developer Program (yearly), Stripe, RevenueCat. Check RevenueCat's current free tier and fees before you commit.
2. **Products.** One subscription (for example monthly and yearly) in Google Play, in App Store Connect and in Stripe. In RevenueCat create the entitlement `premium` (or another id, then set `REVENUECAT_ENTITLEMENT`) and attach the products to it.
3. **Webhook.** In RevenueCat → Integrations → Webhooks: URL `https://api.examelon.app/v1/billing/revenuecat`, and an Authorization header value `Bearer <a long random string>`. Put the same string (without `Bearer `) in the GitHub `production` environment as the secret `REVENUECAT_WEBHOOK_SECRET`, and deploy. Use RevenueCat's "Send test event": the answer is 200 and nothing changes.
4. **SDK.** Add RevenueCat's Kotlin Multiplatform SDK to `composeApp`, set the learner's Supabase user id as the app user id when they sign in, and write the `Purchases` implementation (purchase, restore). Keep the public SDK keys in `AppConfig` (they are public by design); never a secret key.
5. **Store listings.** Subscription text, price, terms and a link to cancel; Apple requires "Restore purchases" and a privacy policy that mentions purchases. Update the privacy text before release.
6. **Tax.** A seller in Brazil may need to issue invoices or collect a tax id for some sales. Ask an accountant before the first charge.
7. **Test** with sandbox accounts (Play license testers, Apple sandbox, Stripe test mode): purchase, renewal, cancel, expiry, restore, and a second device.

## Cancelling and account deletion

The server cannot cancel an Apple or Google subscription. Before deleting an account the app should tell a subscriber to cancel in the store (not built yet; add it to the delete-account dialog when the purchase flow exists). Deleting the account deletes the `subscriptions` row.

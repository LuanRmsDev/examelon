# Selling Premium: legal text to bring back

Subscriptions are **not on sale**, so the Subscription Terms page and every payment mention were removed from the public legal pages on 2026-12-14 (a policy must describe what really happens). **Before the first paid sale, put all of this back**, then re-read [laws.md](laws.md) (consumer, auto-renewal, tax sections) and [store-policies.md](store-policies.md) (subscription rules). Also: ask a lawyer to review it, ask an accountant about invoices and VAT, and decide the open question of a merchant of record for web sales.

## 1. Restore, in order

1. **Page** `composeApp/src/wasmJsMain/resources/legal/subscriptions.html`: recreate from section 2 below (same layout as the other pages). Add `subscriptions` to the menu list in every page's `<details class="menu">`, and add a line to `legal/index.html`.
2. **Terms of Service** (`terms.html`): add back section 8 "Paid plans" (section 3 below), and renumber the sections after it. Re-add "and, if you buy Premium, the Subscription Terms" to section 1; in section 3 mention that Premium removes limits and ads and that paid-for periods are protected; in section 8 (availability) the refund of any prepaid period; in section 9 (suspension) the refund for an account closed through no fault of the user; in the changes section the right to cancel Premium for a refund of the unused period.
3. **Delete account page**: add back section 4 below ("Before you delete: subscriptions").
4. **Privacy Policy**: add the three rows in section 5 below (processors, payment events retention, records kept by law), and reword the Plan row to "You subscribe, or we grant it".
5. **App:** add a "Subscription terms" row to Profile > Legal (`ProfileScreen.kt`) and its URL in `legalUrl` (`AppNavigation.kt`). The paywall must show the same terms, a link to Terms and Privacy, and Restore Purchases (Apple 3.1.2).
6. **Stores:** Data safety "Purchase history", App Privacy "Purchases", and the paid-app trader details. Update `PrivacyInfo.xcprivacy` if needed.
7. Add the operator's **CPF or CNPJ and postal address** back to the privacy page's controller line ("Who we are") and to section 1 of the terms: `, [[FILL: CPF or CNPJ]], [[FILL: postal address]]` after the operator's name.
8. Run `tools/check-legal-placeholders.sh --pages-only`.

## 2. Subscription Terms page (body)

```html
<p class="note">Premium is not on sale yet. These terms apply from the day it is.</p>
<h2>What Premium is</h2>
<p>Examelon Premium is an auto-renewing subscription. It removes ads and the free plan's daily limits on practice and tests, and lets you retake the placement test. It is available per month or per year [[FILL: confirm plans and prices; the price shown by the store or checkout before you pay is the price you pay, taxes included where the law requires]].</p>

<h2>Where you buy, and who handles it</h2>
<ul>
<li><strong>In the Android app:</strong> through Google Play. Google charges you, and its terms and refund rules apply as well.</li>
<li><strong>In the iOS app:</strong> through Apple's in-app purchase. Apple charges you, and its rules apply as well.</li>
<li><strong>On the website:</strong> through Stripe's hosted checkout. We never see your card number.</li>
</ul>
<p>Premium is linked to your Examelon account, so it works on every device where you sign in, whichever platform you bought it on.</p>

<h2>Renewal</h2>
<p>The subscription renews automatically for the same period at the then-current price until you cancel. We will tell you in advance of any price change as the store or the law requires, and a higher price needs your agreement (in the stores, a price rise you do not accept ends the subscription). You are charged at purchase and then no earlier than 24 hours before each renewal (stores) or on the renewal date (website).</p>
[[FILL: if you offer a free trial, say so here: length, what happens after, and that it converts to a paid plan unless cancelled before it ends.]]

<h2>How to cancel</h2>
<ul>
<li><strong>Google Play:</strong> Play Store app, Profile, Payments &amp; subscriptions, Subscriptions, Examelon, Cancel.</li>
<li><strong>Apple:</strong> iPhone Settings, your name, Subscriptions, Examelon, Cancel Subscription.</li>
<li><strong>Website:</strong> the link in your payment receipt email, or write to <a href="mailto:support@examelon.app">support@examelon.app</a> and we cancel it the same business day.</li>
</ul>
<p>Cancelling stops the next renewal. You keep Premium until the end of the period you paid for. <strong>Deleting your Examelon account does not cancel a subscription bought from Apple or Google</strong>: cancel it in the store first, or you may keep being charged. Please do this before you delete the account.</p>

<h2>Refunds and withdrawal</h2>
<ul>
<li><strong>Bought in the stores:</strong> the store handles refunds. Ask Apple (reportaproblem.apple.com) or Google Play (support.google.com/googleplay). We can help with the request.</li>
<li><strong>Bought on our website:</strong> you can cancel and ask for a refund within <strong>7 days</strong> of the first purchase (Brazil's Consumer Code, Art. 49) and, if you live in the EU or UK, within <strong>14 days</strong> unless you asked us to start Premium immediately and then used it, in which case you lose the right of withdrawal for what was used, as the law allows and as shown to you at checkout. We refund to the original payment method within 14 days.</li>
<li>Outside these cases, if Premium does not work as described, tell us. We will fix it or refund the affected period, as your local consumer law requires.</li>
</ul>

<h2>Taxes</h2>
<p>Prices include the taxes the store or checkout adds for your country.</p>

<h2>If your Premium ends</h2>
<p>You move to the free plan. Your account, level, results and reviews stay, and the free plan's limits and ads return.</p>
```

## 3. Terms of Service, "Paid plans" section

```html
<h2>8. Paid plans</h2>
<p>Premium is a paid subscription sold through Google Play, the Apple App Store or our website. Prices, billing, renewal, cancellation and refunds are in the <a href="/legal/subscriptions">Subscription Terms</a>.</p>
```

## 4. Delete account page, subscriptions section

```html
<h2>Before you delete: subscriptions</h2>
<p>Deleting the account does <strong>not</strong> cancel a Premium subscription bought through Google Play or the Apple App Store. Cancel it there first (see <a href="/legal/subscriptions">Subscription Terms</a>). If you paid on our website, we cancel it for you when the account is deleted.</p>
```

## 5. Privacy Policy rows

```html
<tr><td>Google Play, Apple App Store, RevenueCat, Stripe <em>(when Premium is on sale)</em></td><td>Take payment, manage subscriptions</td><td>Purchase status and an anonymous account id. Card details go only to the store or Stripe, never to us</td><td>United States and others</td></tr>
<tr><td>Payment events from our subscription provider (ids only)</td><td>30 days</td></tr>
<tr><td>Records we must keep by law (for example tax records of a paid subscription)</td><td>As long as the law requires (in Brazil usually five years)</td></tr>
```

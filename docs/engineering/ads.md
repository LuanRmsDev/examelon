# Ads

The foundation is built and **switched off**: no SDK is installed, no request is made and no ad is drawn. This page says how it is organized, how to turn an ad on later, and what must be solved before the web gets one.

## Decisions

- AdMob in the Android and iOS apps, AdSense on the web. Each platform has its own ad units and its own rules.
- The rules live in the app (`AppAds` in `composeApp/.../ads/AdsConfig.kt`), not on the server. A change needs a release. The config is plain data, so a server could feed it later without changing any screen.
- A premium plan removes ads through `Entitlements`: `plan/ServerEntitlements` reads the plan the server sent (`GET /v1/me/plan`). Until the app has that answer no ad is shown and no ad SDK starts.
- Nothing about ads is sent to the Examelon server. The only thing kept is a per-day count on the device (`AdHistory`), with no learner content.

## How it fits together

| Piece | What it does |
| --- | --- |
| `AdPlacement` | Every spot where an ad may appear. A spot that is not in the list cannot show one: there is none in an exam, a recording or an audio clip. |
| `AdsConfig` / `AppAds` | One `PlatformAds` per platform: master switch, network, and a `PlacementRule` per placement (ad unit id, minimum seconds between ads, cap per session, cap per day, start only after N finished exercises). |
| `AdPolicy` | Pure rules that answer "may this placement show now?" with an ad unit or a reason to skip. Switch off, premium, consent unknown, learner busy, not configured, then the limits. Tested with a fake clock. |
| `AdHistory` | What was shown (this session in memory, the daily count in `KeyValueStore`). |
| `AdNetwork` | The SDK behind one interface (`start`, `consent`, `showInterstitial`). One implementation per platform, made by `createAdNetwork()`. Today each platform returns `NoAdNetwork`. |
| `AdManager` | What screens call: `bannerUnit(placement)`, `showInterstitial(placement)`, `recordAction()`. Asks the policy, then the network. |
| `AdBanner(unitId)` | Draws a banner through the platform's `NetworkBanner`, or nothing when the id is `null`. |

Per-platform glue is one small file each: `androidMain/.../ads/PlatformAds.kt`, `iosMain/...`, `wasmJsMain/...`.

## Turning an ad on (later)

1. Create the ad unit in AdMob or AdSense. Use Google's **test ad units** while developing; live ones only in release builds.
2. In `AppAds`, set the platform's `enabled = true` and add a `PlacementRule` with the unit id and the limits you want.
3. Add the SDK and implement the platform's `AdNetwork` and `NetworkBanner` (the TODO in each `PlatformAds.kt` names the SDK). `start()` must run the consent form before anything is requested.
4. Call `AdManager.start()` once the first screen is showing, then in a screen: `AdBanner(ads.bannerUnit(AdPlacement.HOME_BANNER))`, or `ads.showInterstitial(AdPlacement.AFTER_RESULT)` at a pause, and `ads.recordAction()` when an exercise ends. Pass `busy = true` for anything an ad must not interrupt.
5. Add the placement to the screen's ViewModel or Route, not to a stateless component (`composeApp/CLAUDE.md`).

## Before the web shows an ad

**Do not paste the AdSense script into the app's page.** The session token lives in `localStorage` (`composeApp/CLAUDE.md`, Web), and an ad script is third-party code that runs with the page's powers: it could read the token. The CSP in `wasmJsMain/resources/_headers` also forbids it today.

Plan: serve the ad from a separate origin (for example `ads.examelon.app`, a static page with its own looser CSP and no session) and show it in the app inside a sandboxed `<iframe>` (`sandbox="allow-scripts allow-popups"`, no `allow-same-origin`). Then the page that loads AdSense never shares storage with the app. The web `NetworkBanner` draws that frame; the JS interop stays in `*.wasmJs.kt` with fixed strings. Update `X-Frame-Options`/`frame-src` in the same change and add the new origin to `docs/engineering/security-review.md`.

## Rules to meet before release

- **Consent.** The EU/UK and some US states require a consent form. AdMob has Google's User Messaging Platform; AdSense needs a Google-certified CMP. `AdConsent.UNKNOWN` blocks every ad until the form is answered.
- **Privacy policy and store forms.** Say that ads are served, by whom and what is collected: the privacy policy, Google Play Data safety, Apple's App Privacy and App Tracking Transparency prompt (iOS).
- **Recordings stay out.** The learner's voice and answers are never given to an ad network, and an ad is never drawn while the microphone is on.
- **`app-ads.txt`** on the web domain for AdMob, and `ads.txt` for AdSense.
- **Do not place ads where a tap can be mistaken for an answer** (close to answer options or the Record button), and never click your own ads.

## Next steps

Nothing below is built. Do them in this order, one concern per pull request.

1. **Decide the first placements per platform.** For example banners on Home, Tests and Practice, and an interstitial after a result. Add each new spot as a line in `AdPlacement`, then give it a rule in `AppAds`.
2. **A placement for moving between features on mobile only.** Add `BETWEEN_FEATURES(AdFormat.INTERSTITIAL)` with rules for Android and iOS and none for the web. Call `AdManager.showInterstitial` in `navigation/AppNavigation.kt` before the `navigate` call, then continue to the destination whether or not an ad was shown. Give it the strictest limits (`minSecondsBetween`, `maxPerSession`, `startAfterActions`), and never run it when the learner is busy. Check Google's current interstitial rules first: not at launch, not in the middle of a task.
3. **Put the banners and the after-result ad in the screens.** In the Route or ViewModel of each screen, not in a stateless component. Call `recordAction()` when an exercise or a test ends.
4. **Android: AdMob.** Add the Google Mobile Ads SDK, write the `AdNetwork` (consent form with the User Messaging Platform, then initialize) and `NetworkBanner` in `androidMain`, with Google's test ad units. Add the AdMob app id to the manifest.
5. **iOS: AdMob.** The same in `iosMain` with the iOS SDK, plus the App Tracking Transparency prompt and the app id in `Info.plist`.
6. **Web: AdSense through an isolated frame.** Build the separate ad origin and the sandboxed iframe described above, add a consent management platform, update the CSP, and add the new origin to `security-review.md`. Do not start this until the isolation is in place.
7. **Legal and store work before any live ad.** Privacy policy, Play Data safety, App Privacy on the App Store, `app-ads.txt` and `ads.txt`.
8. **Premium.** Done in the plans work (`docs/14-plans-limits-and-progress-plan.md`, step 2): `ServerEntitlements` implements `Entitlements`, with tests that a premium learner sees no ad and starts no SDK, and that nothing shows before the plan is known.
9. **Test on devices with test ad units**, then switch the platform on in `AppAds` with live ids in a release build only.

## Considering: control from the server

Today the rules ship inside the app, so changing a cap or turning a placement off needs a release (days on the app stores). Moving them to the server would let you change them at once, per platform, and switch ads off in an emergency. The foundation is shaped for it: `AdsConfig` is plain data and `AdPolicy` only reads it, so nothing in the screens changes.

What it would take, following `new-feature-checklist.md`:

- **Data.** A table for the settings (per platform: enabled, per placement: ad unit id, enabled, limits) in a forward-only migration, with row level security. Public values only; ad unit ids are not secrets.
- **API.** A public read endpoint in `shared/` DTOs (additive, so old apps keep working), cached for a few minutes, with a rate limit. An admin endpoint to change it, in `openapi.yaml`, audit-logged.
- **Admin screen.** A card on the Features hub to view and edit the settings per platform, with a "last changed" note and a master switch per platform. Validation in one place (a placement exists, a limit is positive, a unit id has the right shape).
- **Client.** A repository that fetches the settings at start-up and keeps the last good copy in `KeyValueStore`. `AppAds` stays as the **fallback** (everything off), so an offline or failed fetch never shows an ad that the server turned off. The DI line becomes `AdPolicy(config = remoteOrCached, ...)`.
- **Safety rules.** The server can only switch things off or tune limits; it cannot add a placement the app does not know. An unknown placement in the response is ignored. Ads stay off when the fetch fails and nothing is cached.
- **Premium** stays decided by the entitlement, not by this config.

Recommendation: ship the in-app version first, run with it, and add the server side when you want to change rules without a release. The one thing to avoid now is anything that makes the policy depend on `AppAds` directly; it already takes the config as a constructor argument, so that holds.

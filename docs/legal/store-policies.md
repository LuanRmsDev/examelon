# App store policies

Checklists for Google Play and the Apple App Store, and the answers to paste into their privacy forms. Policies change often: open the linked console page at submission time and compare. Items tagged **(verify)** moved recently.

## Both stores

- [ ] **Privacy policy URL:** `https://examelon.app/legal/privacy` (public, no sign-in, works on mobile). Also reachable inside the app: Profile > Legal (done).
- [ ] **Terms of Use URL:** `https://examelon.app/legal/terms`.
- [ ] **Account deletion** inside the app (done: Profile > Delete account) **and** a web page: `https://examelon.app/legal/delete-account` (Google asks for this URL in the Data safety form).
- [ ] **Support URL and email:** `https://examelon.app` and `support@examelon.app`.
- [ ] **Reviewer access:** a test account (email and password) in the review notes, with Premium granted by hand from the admin dashboard, and instructions for the speaking tests.
- [ ] **Developer identity (EU "trader" status, DSA):** both stores publish the seller's name, address, phone and email for paid apps or in-app purchases sold in the EU. An individual's home address becomes public. A company address or a virtual office avoids that (see [laws.md](laws.md#decisions-for-you), decision 2).
- [ ] **Target audience:** 13+ at most (or 16+). Do **not** include under-13 age bands, and do not enter the Designed for Families (Google) or Kids (Apple) programs.
- [ ] **Countries:** only the markets you reviewed ([laws.md](laws.md#decisions-for-you), decision 4).
- [ ] **Listing claims:** no "guaranteed score"; say "not affiliated with TOEFL, IELTS..." in the description (Apple also rejects use of another brand's name as a keyword or title for a product that is not theirs, guideline 5.2, so use exam names only in descriptive text).
- [ ] **Screenshots** show no real person's data (sample data in `design-system` is fake; keep it).

## Google Play

| Requirement | What to do | State |
| --- | --- | --- |
| **Data safety form** | Fill from the table below; keep in step with the privacy page. Mismatch is a common cause of removal | Answers ready |
| **User Data policy** | Prominent disclosure and runtime consent before accessing the microphone: the system prompt is shown at first record; make sure the Record screen says in plain words why before the prompt | Exists; check the wording |
| **Permissions** | Only `INTERNET` and `RECORD_AUDIO` today. Declare `AD_ID` (`com.google.android.gms.permission.AD_ID`) only when AdMob goes in, and then answer the **Advertising ID declaration** in the console | Done / later |
| **Payments policy** | Digital subscriptions in the app must use **Google Play Billing** (RevenueCat uses it). A link to the web checkout inside the app is regulated; in some regions alternative billing is allowed. **(verify)** | Planned |
| **Subscriptions policy** | Before purchase, show the price, renewal period, what is included, and how to cancel; free trials say when billing starts; cancel path in the Subscription Terms | Page written; the paywall must show the same |
| **Ads policy** | The ad must not disrupt the app, not appear on launch, not cover buttons; AdMob needs a **certified consent tool (Google's UMP)** for users in the EEA, UK and Switzerland | Build with ads |
| **Families policy** | Not applicable (not for children). If the listing or content appeals to under-13s Google may treat the app as child-directed | Keep tone for adults and teens |
| **AI-generated content policy** | Applies to apps that generate content for users with generative AI at runtime. Exercise audio is generated in advance, offline | Not applicable today; re-read if you add an AI tutor |
| **Target API level** | New apps and updates must target a recent API level (each August the minimum moves up one) **(verify)** | Check `targetSdk` before submitting |
| **New personal developer accounts** | Must run a closed test with 12 or more testers for 14 days before production access **(verify)**. A company account does not | Plan 3 weeks |
| **Content rating** | IARC questionnaire: no violence, no user-generated content shared with others, no purchases of random items, ads yes | Easy |
| **App access** | Provide the test credentials | Do |

### Google Play Data safety answers (current behavior)

"Collected" = sent off the device. "Shared" = to a third party that is not our service provider acting for us (processors acting on our behalf are **not** "sharing"; an ad network collecting for itself **is**).

| Data type (Play category) | Collected | Shared | Required or optional | Purpose | Notes |
| --- | --- | --- | --- | --- | --- |
| Email address (Personal info) | Yes | No | Required | Account management, app functionality | |
| Name (Personal info) | Yes | No | Optional | Personalization | |
| User IDs (Personal info) | Yes | No | Required | Account management | Supabase user id |
| Other info (Personal info): year of birth, native language, goals, country | Yes | No | Birth year required, others optional | App functionality, personalization | |
| Voice or sound recordings (Audio) | Yes, **processed ephemerally** | No | Optional (only to use speaking) | App functionality | Not stored. Google allows marking data "processed ephemerally"; check the box |
| Other in-app content: transcript and answers of **placement test** reviews | Yes | No | Optional | App functionality | Kept until account deletion |
| Purchase history (Financial info) | Yes | No | Optional | App functionality | Only the plan status, via RevenueCat. Card data never reaches us |
| App interactions / Other actions: daily counters, test results | Yes | No | Required | App functionality | |
| IP address, device info in server logs (App info and performance / Device or other IDs) | Yes | No | Required | Security, fraud prevention | |
| **When ads are on:** Device or other IDs (advertising ID), approximate location, app interactions | Yes | **Yes** (ad network) | Optional via consent | Advertising | Update the form in the same release |

Also answer: **Data is encrypted in transit: Yes.** **Users can request data deletion: Yes** (in-app and web link). **Independent security review: No.** **Committed to Play Families Policy: No.**

## Apple App Store

| Requirement | What to do | State |
| --- | --- | --- |
| **5.1.1 Privacy policy and data collection** | Link in App Store Connect and in the app; collect only what is needed; ask for permission with a clear purpose string | Done; reword the string |
| **5.1.1(v) Account deletion** | In the app, not just by email | Done |
| **App Privacy ("nutrition label")** | Fill from the table below | Answers ready |
| **Privacy manifest** (`PrivacyInfo.xcprivacy`) | Declares collected data types and **required-reason APIs** (for example `UserDefaults`). Added at `iosApp/iosApp/PrivacyInfo.xcprivacy`. Xcode merges it; each third-party SDK must ship its own. After the first archive, run **Product > Archive > Generate Privacy Report** and compare with the policy | Added; verify in Xcode |
| **Export compliance** | `ITSAppUsesNonExemptEncryption = false` (standard HTTPS only) is set in `Info.plist` | Done |
| **Purpose string** | `NSMicrophoneUsageDescription` should say what happens to the audio: "Examelon listens while you speak so it can check how clearly you said each sentence. The recording is analysed and not stored." | Reword |
| **3.1.1 In-App Purchase** | Subscriptions for digital features unlocked in the app must use Apple IAP (RevenueCat uses it). The US storefront lets apps link to an outside checkout since 2025; other regions are stricter, and fee rules differ in the EU and Japan **(verify)** | Planned |
| **3.1.2 Subscriptions** | The purchase screen shows the name, length, price (and price per unit if relevant), a working link to **Terms of Use (EULA)** and **Privacy Policy**, **Restore Purchases**, how to cancel; the metadata must also have the two links | Build in the paywall |
| **4.8 Login services** | If you add Google or other social sign-in, you must also offer **Sign in with Apple** or an equivalent privacy-preserving option. The auth screen has a note "Google and Apple buttons come later" | Keep in mind |
| **App Tracking Transparency** | Needed only if ads track across other companies' apps and sites: add `NSUserTrackingUsageDescription` and show the prompt (Google's UMP can sequence it). Set `NSPrivacyTracking` true and list domains | With ads |
| **Age rating** | Complete the questionnaire (new age categories 13+, 16+, 18+ since 2025; **verify**). Choose "ads" and "no unrestricted web access". Never choose Kids | Do at submit |
| **Content from other sources / 1.2 UGC** | Not applicable, no user-to-user content | Fine |
| **Trader status (EU)** | Declare in App Store Connect | Do |
| **2.1 Completeness / 2.3 Metadata** | Test account, no placeholder content, the screenshots match the app, no mention of Android | Do |
| **EULA** | Use Apple's standard Licensed Application EULA, or upload ours; either way the Terms page has the clause on Apple as third-party beneficiary | Done |

### App Privacy answers (current behavior)

"Data Used to Track You" = **none today**. "Data Linked to You" (all used for **App Functionality**, none for tracking):

- **Contact Info:** Email Address; Name (optional)
- **Identifiers:** User ID
- **User Content:** Audio Data (analysed, not stored), Other User Content (placement-test reviews)
- **Purchases:** Purchase History (once Premium exists)
- **Usage Data:** Product Interaction (test results, counters)
- **Diagnostics:** none (we collect no crash reports; add if you add Crashlytics or Sentry)

When ads are on: add **Identifiers: Device ID** and **Usage Data: Advertising Data**, linked and **used to track** (ads), and update the privacy policy, manifest and ATT in one release.

## Pre-submission run

1. Fresh install, create an account: the notice with links to Terms and Privacy is visible.
2. Record: the permission prompt appears only when you press record, with the new text.
3. Profile > Legal opens each page; Delete account works and removes the account.
4. No `[[FILL` text on any legal page (`tools/check-legal-placeholders.sh`).
5. Data safety and App Privacy match [data-inventory.md](data-inventory.md).

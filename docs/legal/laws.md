# Laws and regulations

Organized by what Examelon does today: a solo-operated app (operator in Brazil) with accounts, a short profile, test results, voice analysed in memory, learners of 13 and over anywhere in the world, and (planned) ads on the free plan and paid subscriptions. Status: **Done** (built or written), **Needs you** (decision or filling in), **Build** (code to write before the claim in the policy is true).

## 1. Privacy and data protection

| Law | Applies because | Main duties | Status |
| --- | --- | --- | --- |
| **Brazil LGPD** (Lei 13.709/2018) | The operator is in Brazil and so are likely users | A legal basis per use (Art. 7); notice (Art. 9); rights in Art. 18, answered in 15 days for a full statement; a named *encarregado* with public contact (Art. 41); a record of processing (Art. 37, see [data-inventory.md](data-inventory.md)); report a security incident that may cause relevant risk to the ANPD and the people affected (Art. 48; ANPD Resolution CD/ANPD 15/2024 sets **3 business days**, **verify**); international transfers need a safeguard (Art. 33; ANPD Resolution 19/2024 standard clauses); children's data in their best interest (Art. 14) | Privacy page written. Needs you: name the encarregado, sign standard clauses with US processors (most accept them in their DPA). Keep a DPIA (*RIPD*, Art. 38) ready: [data-inventory.md](data-inventory.md#impact-assessment-short) |
| **Brazil, ECA Digital** (Lei 15.211/2025, in force from March 2026, **verify**) | Online services likely to be used by minors | Best-interest design, no profiling-based ads to minors, age assurance proportionate to risk, parental supervision tools for accounts of under-16s, no unnecessary data | **Needs you.** This is the main reason to raise the minimum age to 16 or 18 (see decisions). Ask the lawyer how it applies to an exam-prep app |
| **Brazil, Marco Civil da Internet** (Lei 12.965/2014), Decreto 8.771/2016 | Internet application provider | If you operate as a company (*pessoa jurídica*), **keep access logs (IP, time) for 6 months** in a controlled place (Art. 15), and give them to a court on order | Needs you: set Caddy/Docker log retention to match (see [data-inventory.md](data-inventory.md)). The privacy page has a marker for this |
| **EU GDPR** (2016/679) | Users in the EU/EEA (the app is offered worldwide, in English) | Legal basis, notice (Art. 13), rights (Art. 12 to 22, one month), records (Art. 30), security (Art. 32), breach to the authority in **72 hours** (Art. 33), DPIA for high risk (Art. 35), transfers (Chapter V), processors under contract (Art. 28), representative in the EU if you have no establishment there (**Art. 27**) | Privacy page written. Needs you: decide on an EU/UK representative (cheap services exist, or limit the markets); accept the processors' DPAs |
| **GDPR Art. 8, age of digital consent** | Consent-based processing for a child | 13 to 16 depending on the member state (for example 16 in Germany, the Netherlands and Ireland, 15 in France, 14 in Spain and Italy; **verify per country**) | Mostly avoided by relying on contract, not consent, and by a higher minimum age |
| **EU ePrivacy Directive Art. 5(3)** | Storing or reading data on a device | Consent unless strictly necessary | Done: only necessary storage today ([/legal/storage](../../composeApp/src/wasmJsMain/resources/legal/storage.html)). Build: consent before ads |
| **UK GDPR, Data Protection Act 2018, PECR** | UK users | Same as GDPR plus a UK representative if no UK establishment; ICO **Children's Code** applies to services likely used by under-18s (high privacy defaults, no nudging, limited profiling) | Needs you: read the Code's 15 standards once; the app already collects little. ICO data protection fee is for UK-established controllers, so probably not due (**verify**) |
| **EU Data Act, NIS2, DSA** | Cloud and intermediary services | The Data Act and NIS2 target larger entities and providers; the DSA's trader-contact duty reaches app stores listing you | Nothing for you except the store's **trader** form (below): your address and phone will be shown publicly in the EU |
| **California: CCPA/CPRA, CalOPPA** | California users | CalOPPA: any site or app collecting personal data from Californians needs a privacy policy with specific content (**applies at any size**). CCPA/CPRA applies only above thresholds (about US$26 million revenue, or 100,000 consumers or households, or 50% of revenue from selling/sharing): not met today, but the policy already gives the rights | Done (policy). Build: a "privacy choices" entry and Global Privacy Control handling when ads go live |
| **Other US states** (Virginia, Colorado, Connecticut, Texas, Oregon and about 15 more) | Residents | Each has thresholds (most 100,000 consumers); Texas and a few have none except for small businesses as the SBA defines them | Policy covers the common rights. Re-check when you grow |
| **US COPPA** (16 CFR 312; amended rule in force 2025, compliance by April 2026, **verify**) | Under-13s | Verifiable parental consent before collecting personal data from a child under 13 | Avoided: no under-13 accounts, year of birth gate, no child-directed marketing. Do **not** put cartoon art, "kids" wording or a kids category on the listing. Stores' target-audience form must not include under-13 |
| **Canada PIPEDA, Quebec Law 25** | Canadian users | Consent, access, a person in charge, breach notification | Covered by the same practices |
| **Australia Privacy Act** | Australian users | Small-business exemption (under A$3m turnover) applies, but a Children's Online Privacy Code is coming (end 2026, **verify**) | Watch |
| **Illinois BIPA, Texas CUBI, Washington biometrics** | Voice | These cover *voiceprints used to identify a person* | We **do not** create voiceprints or identify by voice. The policy says so. Never add speaker identification without a consent flow and a lawyer |
| **India DPDP Act 2023**, **Korea PIPA**, **Japan APPI**, **China PIPL**, **Turkey KVKK**, **Argentina, Chile, Colombia and others** | Any resident can sign up | Notice, consent or basis, rights, sometimes local representation or data localisation (China) | You cannot serve every country perfectly. Use the store consoles to **limit the countries** to markets you have reviewed (start with Brazil, the EU, UK, US, Canada) and widen later. China requires more: do not offer it |

## 2. Consumer, payment and tax law

| Law | Why | What it demands | Status |
| --- | --- | --- | --- |
| **Brazil Consumer Code** (CDC, Lei 8.078/1990) Art. 49; **Decreto 7.962/2013** (e-commerce) | Selling to consumers online | 7-day right of withdrawal for distance sales; clear price, supplier identity, contact and a way to cancel; confirm the order | Subscription page written. Needs you: supplier identity (CNPJ and address) on checkout |
| **EU Consumer Rights Directive**, **Digital Content Directive 2019/770**, **Directive 2023/2673** | Selling to EU consumers | 14-day withdrawal (lost for digital content you start with the buyer's express consent and acknowledgement); conformity remedies; a **withdrawal function** ("withdraw here" button) in online contracts from **19 June 2026** (**verify**); Germany also requires a cancellation button for subscriptions | Pages written. Build, if you sell on the web: the button and the express-consent checkbox at checkout. Store purchases follow the stores' own flows |
| **US auto-renewal laws** (California ARL and about 30 states), **FTC ROSCA** | Auto-renewing subscriptions | Clear terms before purchase, express consent, an easy online way to cancel, a reminder before annual renewals in some states | Subscription page covers it. The FTC "click to cancel" rule was struck down in 2025, but ROSCA and state laws remain |
| **Tax** | Brazil (ISS/PIS/COFINS, invoice), EU/UK VAT on digital services to consumers, US sales tax | In the stores, Apple and Google are the seller of record and collect and pay sales taxes; you invoice them. On the web, **you** are the seller: EU VAT (non-Union OSS), UK VAT and US state tax can apply from the first sale | **Needs you:** ask an accountant. Strong recommendation: sell on the web through a *merchant of record* (Paddle, Lemon Squeezy, or Stripe's merchant-of-record product, **check availability in Brazil**), or do not sell on the web at first |
| **PCI DSS** | Cards | With a hosted checkout and no card data touching your server you fit the lightest level (SAQ A) | Done by design ([payments.md](../engineering/payments.md)) |
| **Anti-spam**: Brazil (LGPD, CDC), EU ePrivacy Art. 13, CAN-SPAM, CASL | Email | We send only account mail (confirmation, reset). Marketing mail needs opt-in and an unsubscribe | Do not send newsletters without a separate opt-in box |

## 3. AI, speech and content

| Law | Why | What it demands | Status |
| --- | --- | --- | --- |
| **EU AI Act** (2024/1689) | Speech recognition and automatic scoring; **generated voices** in exercises | (a) AI systems that **evaluate learning outcomes** are listed as high-risk in Annex III (education). A low-stakes practice tool with disclaimers is the argument for lower risk, but get the lawyer's view before you market scores or add certificates or school use. (b) **Art. 50**: tell people when they interact with an AI system, and mark synthetic audio so it is machine-detectable | Needs you: decide, with the lawyer, if scoring is in scope. Build: say "generated voice" in the exercise where a voice is synthetic. Dates moved in 2025 to 2026 proposals: **verify** what applies from August 2026 |
| **Brazil AI bill (PL 2338/2023)** | Pending | Not law yet | Watch |
| **Copyright**: exercises, audio, TTS and Whisper | Content must be original or licensed | Keep the allow-list of sources (`docs/11-listening-plan.md`); check the **commercial-use terms of every voice generator** (the macOS system voices are development only); keep an open-source licence screen; Whisper and whisper.cpp are MIT | Done: process. Needs you: keep receipts of licences for each content source |
| **Trademarks** of TOEFL, IELTS, etc. | Names appear in the app | Nominative use only plus a non-affiliation notice | Done: [/legal/disclaimer](../../composeApp/src/wasmJsMain/resources/legal/disclaimer.html). Do not use exam logos. Do not call mock tests "official" |
| **Advertising law** (Brazil CONAR, FTC, ASA) | Marketing claims | No guarantee of a score; no fake testimonials; disclose ads | Do not write "guaranteed score" anywhere |

## 4. Accessibility

| Law | Why | Status |
| --- | --- | --- |
| **European Accessibility Act** (Directive 2019/882, applies from 28 June 2025) | E-commerce services sold to EU consumers | Micro-enterprises (fewer than 10 staff and turnover or balance sheet up to 2 million euro) are **exempt for services**. Publish a statement anyway: [/legal/accessibility](../../composeApp/src/wasmJsMain/resources/legal/accessibility.html) |
| **Brazil LBI** (Lei 13.146/2015), **ADA** (US lawsuits against inaccessible apps and sites are common) | Accessibility | Test with TalkBack, VoiceOver, keyboard; make contrast and labels a release check. Needs you |

## 5. Security duties that the privacy text promises

Encrypted transport, access control, no direct database access from apps, admin MFA, audit log, backups, breach plan. All are in [security-review.md](../engineering/security-review.md) except the breach plan: [requests-and-incidents.md](requests-and-incidents.md).

## Decisions for you

1. **Minimum age: 13 (today) or 16.** At 13 you are inside the GDPR age-of-consent band in several EU countries, inside the ICO Children's Code, inside Brazil's ECA Digital and LGPD Art. 14 (minors up to 18), and the stores treat the app as aimed partly at teens (more ad restrictions). At 16 most of that falls away. The code gate is `ProfileOptions.MINIMUM_AGE`; the age appears in the privacy page (section 11) and terms (section 2). **Recommendation: 16**, and 18 for paid plans on the web.
2. **Who is the operator?** An individual (CPF) or a company (CNPJ, for example MEI)? It changes the log-retention duty, the tax, the stores' account type (an individual's name and address show in the listing; an organization needs a D-U-N-S number), and your personal liability. Recommendation: a company before you take money.
3. **Where to sell on the web:** merchant of record, Stripe alone, or not at launch.
4. **Which countries** to enable in the stores at launch.
5. **EU/UK representative:** appoint one, or exclude those markets until you do.
6. **Retention of the placement review:** kept until account deletion today. A 24-month limit or "delete after N months of inactivity" is a stronger privacy position; say so in the policy if you add it.

## Promises the product must keep

The public pages promise these. Each is a work item; none should ship before the page's sentence is true or the sentence is removed.

| Promise on the pages | Where | Work |
| --- | --- | --- |
| Links to Terms and Privacy in the app | Profile > Legal rows open nothing today (`nav.comingSoon`) | **Done in this change**: they open the web pages |
| Sign-up says "By creating an account you accept the Terms and Privacy Policy" | Auth screen | **Done in this change** |
| Microphone permission is asked before recording, with a clear reason | Android runtime permission, iOS `NSMicrophoneUsageDescription` | Exists; reword the iOS text to say the audio is not stored (below in store-policies) |
| Consent screen before any ad request; a way to change the choice | Ads | Build with the ad SDK (Google's UMP for AdMob, a certified CMP for AdSense). Add a "Privacy choices" row in Profile > Legal |
| GPC honoured on the web | Ads on web | Build with the web ad isolation described in `ads.md` |
| Server logs kept 30 days at most | `deploy/docker-compose.yml` | **Done in code** (size rotation). **You, once on the VM:** the monthly recreate job in `docs/engineering/operations.md`, otherwise the 30 days is not guaranteed |
| Deleting an account warns about store subscriptions | Delete dialog | Build when purchases exist (already noted in `payments.md`) |
| A person can ask for a copy of their data | `privacy@` | Manual runbook today ([requests-and-incidents.md](requests-and-incidents.md)); an in-app export is optional |
| "Generated voice" label | Exercises with synthetic audio | Build if the lawyer confirms AI Act Art. 50 applies |
| Support mailbox for security reports | `support@`, subject "Security" | Nothing; add `security@` later if you want it |

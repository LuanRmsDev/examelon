# Examelon app screens — design spec

As of Nov 22, 2026. Exported from the Claude doc [Examelon app screens — design spec](https://claude.ai/artifact/T3fCGLB3buXC4CUod34SyC); the screens live on the [Examelon app screens](https://claude.ai/artifact/PeNb5UZRwqAMFGvnajj1Ah) canvas.

## Overview

The [Examelon app screens](https://claude.ai/artifact/PeNb5UZRwqAMFGvnajj1Ah) canvas holds 5 app screens and a component library, each in light and dark, built on the [Examelon design system](https://claude.ai/artifact/GCVv9UmLStoCcDDpA2jb8B).

| Screen | Artboards | Frame (px) |
| --- | --- | --- |
| Sign in | Light, Dark | 390 × 844 |
| Home | New user, After placement test (each in light and dark) | 390 × 844 |
| Tests | Light, Dark | 390 × 844 |
| Practice | Light, Dark | 390 × 844 |
| Profile | Light, Dark | 390 × 980 |

- The canvas has two pages. Mobile has 4 rows (Authentication, App · Light, App · Dark and Components); Web holds the desktop screens described under Web.
- Each dark artboard renders its light screen with the dark theme, so a change to a light screen shows in both.
- App copy is in English only, per the product decision. The user shown is sample data (Maya Santos).

## Navigation

Every app screen has the same bottom navigation bar with 4 tabs. It is one shared component, so a change to it updates every screen.

| Tab | Icon | Opens |
| --- | --- | --- |
| Home | House | Home |
| Tests | Stopwatch (the design system's exam timer icon) | Tests |
| Practice | Graduation cap | Practice |
| Profile | Person | Profile |

- Active tab: the icon sits on a `brand-soft` pill, and icon and label turn `brand` green. Inactive tabs use `ink-muted`. The pill marks the active tab by shape, not only by color.
- Bar: `surface` background with a hairline top border, 84 px tall including 24 px for the home indicator. Labels are 12 px semibold.
- Other links in the prototype: the Home shortcuts open Tests and Practice, and Log out on Profile returns to Sign in.

```mermaid
flowchart LR
  SignIn[Sign in] -->|after sign in| Home
  subgraph Tabs[Bottom navigation: every tab opens any other tab]
    Home --- Tests --- Practice --- Profile
  end
  Home -->|Get started shortcut| Tests
  Home -->|Get started shortcut| Practice
  Profile -->|Log out| SignIn
```

Sign in leads to Home. Inside the app the 4 tabs switch freely, the Home shortcuts open Tests and Practice, and Log out on Profile returns to Sign in.

## Sign in

The sign-in screen is deliberately minimal: the logo, two fields and one button, centered as a group in the middle of the screen.

- Logo: the horizontal lockup (chameleon mark and wordmark), 182 × 36 px. The mark is `brand` green and the wordmark is `ink`.
- Fields: Email and Password, 52 px tall, with the placeholder text inside. Their labels are hidden on screen but read by screen readers.
- Button: "Sign in", `brand` fill, full width.
- "Forgot password?" is a quiet link under the password field. It swaps the form for one email field and a "Send reset link" button, with a "Back to sign in" link. The reset link opens a web page (`reset-password.html`) with two password fields.
- Not on this screen yet: Continue with Apple or Google, and the Terms and Privacy line.

## Home

Home greets the user by name ("Good afternoon, Maya") and has two states, depending on whether the placement test is done.

### Before the placement test

- Subtitle: "Let’s find out where you stand."
- Placement test card: eyebrow "Placement test", title "Find your English level", description "One adaptive test across all six skills. You get a level from A1 to C2 for each one.", details "About 20 min" and "6 skills", and the primary button "Start placement test".
- "Get started" list: "Pick a target exam" (opens Tests) and "Practice a skill" (opens Practice).

### After the placement test

- Subtitle: "Here’s where you’re starting from."
- Level card: a large B2 badge with "Upper intermediate" and "Initial level · Placement test, Nov 18", then one row per skill, then the note "Provisional until you practice more. Levels update as you go."
- Recommendation card: "Speaking is your lowest skill" with the primary button "Practice speaking" (it is the one main action on Home; changed from secondary in the Lingo pass).

| Skill | Initial level (sample) |
| --- | --- |
| Listening | B2 |
| Speaking | B1 |
| Reading | C1 |
| Writing | B2 |
| Grammar | B2 |
| Vocabulary | B2 |

The overall B2 is consistent with the product rule that the overall level is the average of the 4 core skills (listening, speaking, reading, writing).

## Tests

Tests lists the 10 official exams Examelon prepares for, under the subtitle "Mock tests that follow each exam’s format." Each row shows the exam name, the skills it covers and its score scale, with a chevron.

| Exam | Row details |
| --- | --- |
| TOEFL iBT | 4 skills · Score 1–6 |
| IELTS Academic | 4 skills · Band 0–9 · Target tag |
| IELTS General Training | 4 skills · Band 0–9 |
| Cambridge B2 First | 4 skills · Cambridge English Scale |
| Cambridge C1 Advanced | 4 skills · Cambridge English Scale |
| Cambridge C2 Proficiency | 4 skills · Cambridge English Scale |
| TOEIC Listening & Reading | 2 skills · Score 10–990 |
| PTE Academic | 4 skills · Score 10–90 |
| SVAR Spoken English | Speaking only · 6 subscores |

The user’s target exam carries a "Target" tag with an `exam-soft` fill.

## Practice

Practice lists 9 test types: 6 single skills and 3 combined skills, under the subtitle "Train one skill at a time, at your own pace." Each row has an icon tile, the type’s name and example tasks.

| Test type | Group | Examples shown |
| --- | --- | --- |
| Listening | Skill | Conversations, lectures, announcements |
| Speaking | Skill | Interviews, read aloud, free talk |
| Reading | Skill | Passages, gap fills, matching headings |
| Writing | Skill | Essays, emails, academic discussions |
| Grammar | Skill | Gap fills, sentence building, error spotting |
| Vocabulary | Skill | Word completion, word formation |
| Listening & speaking | Combined skills | Listen and repeat, retell a lecture |
| Listening & writing | Combined skills | Dictation, summarize what you hear |
| Reading & writing | Combined skills | Summarize a text, describe a chart |

Skill rows show the skill’s icon in its color on a matching soft tile. Combined rows show both skill icons on a neutral `surface-sunken` tile.

## Profile

Profile holds the user’s details, the theme setting, legal links and log out. It is drawn 980 px tall to show the whole page; on a phone it scrolls under the fixed navigation bar.

- Header: a full-width `brand` band with the initials avatar, the same greeting as Home ("Good afternoon, Maya"), the email and a small "Free plan" or "Premium plan" pill.
- Your details (each row opens its setting): Native language, Portuguese; Target exam, IELTS Academic; Target score, Band 7.5; Exam date, Mar 14, 2027.
- Appearance: a three-option selector, System (the default), Light and Dark, each with an icon, and the note "System follows your device setting." In the prototype, choosing Light or Dark switches the whole screen at once.
- Legal: Terms of Service, Privacy Policy and Open-source licenses.
- Log out: a secondary button. In the prototype it returns to Sign in.
- Delete account: a quiet text action under Log out. It opens a dialog that says what goes away and that it can't be undone, with Cancel and a danger-colored "Delete account"; on success the app returns to Sign in.

## Web

The web version has the same 5 screens and content as mobile, on the canvas’s Web page, in light and dark. A left sidebar replaces the bottom navigation, and lists become card grids.

- Frames: 1440 × 900 px. The pages are fluid: they fill the browser window, and in a narrow window the sidebar and columns stack.
- Sidebar: 240 px wide on `surface`, with the logo, then Home, Tests, Practice and Profile with the same icons as mobile. The active item has a `brand-soft` background and `on-brand-soft` text. Like the mobile bar, it is one shared component.
- Content: centered, up to 1040 px wide, with page titles at 34/40 px.

| Screen | Web layout |
| --- | --- |
| Sign in | Logo, Email, Password and "Sign in" in a centered card, 420 px wide |
| Home, new user | Placement test card (2/3 width, larger title) beside the "Get started" list |
| Home, after placement test | Level card with the 6 skills in a 3-column grid; side column with the recommendation and a "Your goal" card (exam, target score, exam date) |
| Tests | The 10 exams as a 3-column card grid |
| Practice | Skills and Combined skills as 3-column card grids |
| Profile | The greeting band across the top; below it two equal columns: the learner's things on the left (Your details, Your level, Plan) and the app's on the right (Appearance, Practice, Legal, Log out) |

The "Your goal" card exists only on web; it reuses the target exam, target score and exam date from Profile.

## Components

The Components row holds the shared bottom navigation and 9 reference sheets. Each sheet shows its variants in light and dark side by side.

| Sheet | Variants |
| --- | --- |
| Buttons | Primary (one per screen), Secondary, Inverted (social sign-in), Disabled, Quiet |
| Text fields | Default, Filled, Focused, Error ("Enter a valid email address."), Password with Show |
| Theme selector | System selected (default), Light selected, Dark selected |
| List rows | Section header, Navigation row (icon, title, description), Exam row with Target tag, Value row, Simple row |
| Cards | Feature card, Recommendation card, Level summary |
| Badges & tags | Level badges A1 to C2, Large badge, Provisional badge, Target tag, Exam name tags |
| Skill level rows | Skill icon in its color, skill name, level badge |
| Avatar | Initials at 64, 40 and 32 px; Profile header |
| Bottom navigation states | Each of the 4 tabs active |

Only the bottom navigation is wired into the screens. The other sheets match the screens’ styling but are not linked to them, so editing a sheet does not change the screens.

## Light and dark themes

Every screen and sheet is styled with Examelon design system tokens, so light and dark differ only in token values.

| Token | Light | Dark | Used for |
| --- | --- | --- | --- |
| `canvas` | #F7F6F1 | #0F1714 | Screen background |
| `surface` | #FFFFFF | #17221D | Cards, list rows, fields, navigation bar |
| `surface-sunken` | #EFEEE7 | #0B120F | Theme selector track, combined-skill tiles |
| `border` | #E2E1D8 | #2A3832 | Card outlines, row dividers |
| `border-strong` | #858F89 | #6A7A72 | Field and secondary button borders |
| `ink` | #14231C | #EEF1EC | Primary text |
| `ink-muted` | #4A5A52 | #AAB7B0 | Descriptions, inactive tabs |
| `ink-subtle` | #5F6C66 | #8E9C95 | Chevrons, placeholders |
| `brand` | #1E7B4F | #4CC38A | Primary buttons, active tab, logo mark, eyebrows |
| `brand-soft` | #E2F1E8 | #173A2B | Active tab pill, icon tiles, avatar |
| `exam-soft` | #E5E9F3 | #1A2541 | Target tag |
| `focus-ring` | #2560C4 | #82B0FF | Keyboard focus |

- Skill icons use the skill colors (`skill-listening` to `skill-vocabulary`); level badges use the CEFR ramp (`level-a1` to `level-c2`).
- Type: Bricolage Grotesque for titles, badges and the avatar; Instrument Sans for everything else. Tab titles are 34/40 px, the Home greeting 26/32, card titles 20/26, body text 15/22 and captions 12/16.
- Corners: 12 px for buttons, fields and icon tiles; 16 px for cards and lists; fully rounded for badges and the active tab pill.

## Practice: choosing a task type

Added Dec 18, 2026 (NAV-07), built from the existing components; no canvas design yet.

- After a practice type opens, the first screen is "Choose a type of task": a `Grid` (`GridCell.Wide`) of task-type cards. Each card (`TaskTypeCard`) has the type's name (card title), a one-line description (body, `ink-muted`), a count ("12 sets", "3 tests"; Speaking shows none), the "Prepares for" tags and a chevron.
- The learner's target exam leads the "Prepares for" tags as a "Target · IELTS Academic" tag (`exam-soft`), and the types that exam uses come first. Without a target exam the order is alphabetical (Speaking keeps its groups).
- Opening a type shows its sets or tests under the type's name and description, with the Level chips where there is more than one level. Back returns to the task types.
- Practice is never split by exam; exam names appear only in the "Prepares for" tags.

## Open items

These are the gaps in the design as it stands.

- [ ] Give each list item its next screen: each exam, the Your details rows and the legal links. (Each practice type now opens "Choose a type of task", above; it still needs a canvas design.)
- [ ] Link Sign in to Home, and design the screens after "Start placement test" and "Practice speaking".
- [ ] Decide whether Sign in gets Continue with Apple or Google, and the Terms line. (Forgot password and Delete account are built; they need a proper design pass.)
- [ ] Link the screens to the component sheets, so one edit updates every screen.
- [ ] Replace sample data (Maya Santos, levels, dates, target exam) with real content rules.

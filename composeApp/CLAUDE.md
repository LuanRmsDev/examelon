# Client architecture (Android, iOS, web)

`composeApp/` is one Compose Multiplatform UI for all three platforms. One architecture applies to all of them: **MVI on top of the multiplatform `ViewModel`**. Read this before adding or changing a screen. The UI itself follows `../design-system/CLAUDE.md`.

## Pattern: MVI

Data flows one way: **Intent → ViewModel → State → Screen → Intent**.

```
Screen (stateless composable)
   │  onIntent(Intent)                ▲  state: StateFlow<State>
   ▼                                  │
ViewModel ── Effect (Channel) ──▶ Route composable (navigation, snackbar, haptics)
   │
   ▼
Repository (interface)  ◀── implemented in data/ (Ktor client, Supabase, platform storage)
```

Why MVI here: the existing screens are already state machines (`Stage`, `Step`), an exam has a timer and answers that must survive rotation, and the same UI runs on three platforms. One immutable `State` makes each screen testable without a UI and restorable after Android recreates the activity.

### The four pieces of a feature

Each feature is a package (`listening/`, `listenrepeat/`, `settings/`, `auth/`) with these files:

| File | Contains | May import |
| --- | --- | --- |
| `XContract.kt` | `XState` (immutable `data class`), `XIntent` (sealed interface: what the user or system did), `XEffect` (sealed interface: one-off events) | `shared`, Kotlin stdlib |
| `XViewModel.kt` | Extends `androidx.lifecycle.ViewModel`. Holds `MutableStateFlow<XState>`, exposes `StateFlow`, one entry point `onIntent(XIntent)`, and `effects: Flow<XEffect>` from a `Channel` | Contract, repositories (interfaces), `shared`, coroutines |
| `XScreen.kt` | `XRoute` (gets the ViewModel, collects state, handles effects) and `XScreen(state, onIntent)` (stateless, previewable) | Compose, `ui/components`, Contract |
| `XRepository.kt` | Interface the ViewModel needs, in feature vocabulary. The Ktor/Supabase implementation sits beside it or in `data/` | Ktor client, Supabase, `shared` |

### Rules

1. **State is immutable and complete.** One `data class` (or a sealed interface for a pure stage machine). The screen renders from it and nothing else. No second source of truth in `remember`, except purely visual state (focus, scroll, an expanded card).
2. **No Compose in a ViewModel.** No `mutableStateOf`, `mutableStateMapOf`, `@Composable`, or `androidx.compose.*` imports. Use `StateFlow`.
3. **`onIntent` is the only way in.** The screen never calls a ViewModel function directly and never mutates state. State changes happen in the ViewModel, preferably as a pure `reduce(state, change): State` so they can be unit tested.
4. **One-off events are Effects, not State.** Navigation, a snackbar, opening a URL, a haptic. Send with `Channel(BUFFERED)` and `receiveAsFlow()`. If it must be shown again after rotation, it is State, not an Effect.
5. **The ViewModel owns async work.** Use `viewModelScope`; hold the `Job` of anything cancellable (timers, loads, recording). It never touches a platform API directly: audio, microphone, storage and clocks come in through interfaces (`AudioPlayer`, `AudioRecorder`, `KeyValueStore`) so tests pass fakes.
6. **Errors are State.** Repositories throw one `ApiException` (move it to `core/`, not `listenrepeat/`); the ViewModel turns it into a message in State. Never swallow `CancellationException`.
7. **Screens do not build their dependencies.** No `ListeningApi()` or `HttpClient {}` inside a composable. Dependencies come from a ViewModel factory (see Dependency injection).
8. **Components in `ui/components` are stateless and know nothing about features.** They take values and lambdas.
9. **Pure rules live outside the ViewModel.** Scoring and validation belong in `shared/`. Session logic with no framework (like `ListeningSession`) is a plain Kotlin class the ViewModel uses; keep it free of Compose state too.
10. **Never put an answer key, secret or service key in the client.** `AppConfig` holds public values only.
11. **Full-screen features use `FeatureScaffold`** (`ui/components/FeatureScaffold.kt`): back control, title block and one centered column, so every feature lines up. Change the frame there, never by copying its `Box`/`Column` into a screen. A screen that needs more room passes `maxWidth`.
12. **Ads go through `AdManager`** (`ads/`), never an SDK call from a screen. Rules per platform are in `AppAds`; everything is off for now. Read `../docs/engineering/ads.md` before turning one on, especially the web part (no ad script in the app's page).

### When MVVM is allowed instead

MVI is the default. A screen may use plain MVVM (a ViewModel exposing `StateFlow<State>` and a few named functions, no Intent type) only when **all** of these hold: it has no more than three actions, no timers or multi-step flow, and the actions do not depend on each other. A one-line KDoc on the ViewModel says why. Screens that only display values and pass callbacks up (Home, Tests, Practice, Profile today) need **no ViewModel at all**: they are stateless composables fed by their parent.

### Navigation

JetBrains **Navigation Compose** with type-safe `@Serializable` routes: one back stack for Android, iOS and the browser (on the web `BindBrowserHistory` ties it to the address bar, so Back and refresh work; the address is readable, `https://examelon.app/#/listen-repeat`, and comes from `navigation/WebAddress.kt`). Routes are declared in `navigation/Routes.kt`, the graph is `navigation/AppNavigation.kt`. Screens never see the controller: the graph gives each one lambdas (`onBack`, `onOpenX`). A ViewModel asks to navigate with an Effect; the Route composable turns it into a lambda call. A tab is a destination wrapped in `AppShell`; "coming soon" is a dialog destination. A new screen is a new route plus one `composable<>` entry, never a boolean in `remember`, and a line in `WebAddress.kt` (`webAddress` and `routeForAddress`) so the browser shows a name for it; arguments are not in the address.

### Dependency injection

**Koin**, started once per process by `initKoin(store)` from each platform's entry point (Android `ExamelonApplication`, the iOS `MainViewController`, the web `main`), never from a composition, so the container and the ViewModels outlive window changes. The single module is `di/AppModule.kt`: repositories and backends are `single`, ViewModels are `viewModel { }` (screen arguments such as the exam codes come in as `parametersOf`). A Route composable gets its ViewModel with `koinViewModel()`; constructors take interfaces, so tests pass fakes. There is one `ApiClient` (`core/`) for the whole app: it owns the timeouts, the JSON setup and the bearer token, and turns every failure into an `ApiException`. Backends take it as a constructor argument and never build an `HttpClient`. No top-level singletons such as `val supabase`: the Supabase client exists only inside the module, and `auth/` hides it behind `AuthRepository` and `SessionRepository`.

### Platform code

Use `expect`/`actual` only for things the platform must do (audio, storage, microphone, local API host). Keep each `actual` thin and free of business logic. Per-platform folders: `androidMain`, `iosMain`, `wasmJsMain`.

### Testing

- ViewModels: `kotlinx-coroutines-test`, fake repositories, assert the sequence of States and Effects for a sequence of Intents. No UI needed.
- Reducers and session logic: plain unit tests in `commonTest`.
- Every Intent that changes state has a test; every Effect has a test.

## Web (Compose for Web, Wasm)

Same architecture, same ViewModels. What is different:

- **Recommendation recorded.** Industry practice for a public web product is TypeScript with React (Next.js when SEO matters). We deliberately use Compose Wasm for the signed-in app: one codebase for a solo developer, no SEO need behind a login. If public pages that must be found by search engines are ever needed (landing, pricing, blog), build them as a **separate static site** (Astro or similar). Do not render them with Compose, which draws on a canvas and gives crawlers nothing to read.
- **Security headers are part of the build.** `src/wasmJsMain/resources/_headers` is deployed with the app (Cloudflare static assets read it). Change a domain the app talks to (API, Supabase, CDN) and update its `Content-Security-Policy` in the same change.
- **The session lives in `localStorage`** (Supabase's default on web), so any injected script can read it. Therefore: no `innerHTML`, no third-party scripts, no `eval`, JS interop only in `*.wasmJs.kt` files and with fixed strings, never built from user data.
- **Static pages** next to the app (`confirmed.html`, `reset-password.html`) get tokens in the URL fragment: no external resources, no analytics, `Referrer-Policy: no-referrer`.
- Keep the first load small: check the size of `composeApp.wasm` when adding a dependency, and say so in the PR if it grows noticeably.
- The admin dashboard is not part of this app. It is plain HTML and JavaScript served by the server; its rules are in `../server/CLAUDE.md`.

## Known deviations and migration order

These predate this document. Do not copy them. When you touch one of these areas, migrate it in the same change if it is small, or say in the PR that you left it.

1. ~~`listening/`, `listenrepeat/`~~ **Migrated** (`*Contract`, `*ViewModel`, `*Screen`, ViewModel tests): the reference implementations to copy. Audio hardware (player, microphone) stays in the Route composable; the ViewModel asks for it with Effects and gets the outcome back as Intents, and a screen recreated mid-recording is reported as interrupted instead of left hanging.
2. ~~Each API owned an `HttpClient`~~ **Migrated**: one `ApiClient` shared by `ListeningApi` and `ListenRepeatApi`, with tests.
3. ~~`settings/`, `auth/`~~ **Migrated** (`SettingsStorage` + `SettingsViewModel`, `AuthRepository` + `AuthViewModel`, `SessionRepository` + `SessionViewModel`, with tests).
4. ~~`App.kt` navigation as booleans, global `val supabase`~~ **Migrated** to Navigation Compose and Koin. Nothing is left on this list.

Rotation: Android declares `configChanges` for `MainActivity`, so a rotation (or a resize, dark-mode or font change) does not recreate the activity: Compose recomposes, ViewModels, the back stack, the audio player and a recording in progress carry on untouched. The ViewModels and the back stack also survive when Android does recreate the activity for another reason (process death restores the routes; ViewModel state does not survive process death). iOS and the browser do not recreate anything on rotation or resize. Keep it that way: never start Koin or build a ViewModel's dependencies inside a composable, and do not remove `configChanges` without checking audio and recording.

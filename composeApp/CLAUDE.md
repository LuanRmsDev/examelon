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
2. **No Compose in a ViewModel.** No `mutableStateOf`, `mutableStateMapOf`, `@Composable`, or `androidx.compose.*` imports. Use `StateFlow`. (The current controllers break this; see the migration list.)
3. **`onIntent` is the only way in.** The screen never calls a ViewModel function directly and never mutates state. State changes happen in the ViewModel, preferably as a pure `reduce(state, change): State` so they can be unit tested.
4. **One-off events are Effects, not State.** Navigation, a snackbar, opening a URL, a haptic. Send with `Channel(BUFFERED)` and `receiveAsFlow()`. If it must be shown again after rotation, it is State, not an Effect.
5. Tests to add: ViewModel tests for each migrated feature (today only `ListeningSession`, scoring, settings and Wav are tested).

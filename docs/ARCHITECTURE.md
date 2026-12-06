# Architecture

## 1. Overview

Single-activity Compose app, MVVM + Clean Architecture, Gradle multi-module, Hilt DI, Coroutines/Flow. Offline-first: Room (rides) and DataStore (preferences) are the sources of truth.

```
 UI (Compose screens)      feature:*        ── observes StateFlow<UiState>
        │ events                │
 ViewModels (Hilt)         feature:*        ── calls use cases only
        │
 Use cases                 domain:usecase   ── pure Kotlin
        │
 Repository interfaces     domain:repository── pure Kotlin
        ▲ implements
 Data sources              core:datastore, core:database (M2), core:location (M3), core:bluetooth (M7)
        ▲
 Tracking service          service:ride-tracking (M4) — owns active ride lifecycle
```

## 2. Modules

### Present (Milestone 1)

| Module | Type | Purpose | Depends on |
|---|---|---|---|
| `app` | Android app | Application, `MainActivity`, nav graph, app-wide DI (dispatchers, scope, clock, AppInfo) | everything |
| `core:model` | JVM | Domain models/enums (`UserPreferences`, `TrackingMode`, `RideStatus`, …) | — |
| `core:common` | JVM | `UnitConversions`, `MetricFormatter`, dispatcher/scope qualifiers | model |
| `core:design-system` | Android/Compose | Theme + tokens + components | — |
| `core:datastore` | Android | `DataStoreUserPreferencesRepository` + Hilt module | common, domain:repository |
| `domain:repository` | JVM | Repository interfaces | model |
| `domain:usecase` | JVM | Use cases | domain:repository, common |
| `feature:home` | Android/Compose | Home dashboard | design-system, usecase |
| `feature:ride-setup` | Android/Compose | Ride preparation | 〃 |
| `feature:ride-history` | Android/Compose | History list | 〃 |
| `feature:progress` | Android/Compose | Analytics | 〃 |
| `feature:settings` | Android/Compose | Profile + Settings | 〃 |

### Planned

See DECISIONS.md D-003 for the milestone in which each is introduced: `core:database`, `core:location`, `core:permissions`, `core:tracking`, `core:bluetooth`, `core:export`, `core:map-contract`, `domain:calculation`, `domain:analytics`, `service:ride-tracking`, `feature:live-ride`, `feature:ride-details`, `feature:sensor-management`, `feature:export`.

`domain:calculation` (Haversine, speed, moving time, filters, CSC decoding math) is pure Kotlin so the tracking engine's core is fully unit-testable.

## 3. Rules

1. UI never touches GPS/BLE/Room directly; features depend on `domain:usecase` only (enforced by `velo.android.feature` convention plugin dependencies).
2. Domain modules are `velo.jvm.library` — Android classes cannot be imported.
3. Room is the source of truth for saved rides; the tracking engine writes through repositories.
4. The tracking foreground service owns the active ride; UI observes its `StateFlow`.
5. Immutable UI state classes; one `uiState: StateFlow` per ViewModel; events as plain functions.
6. No circular module dependencies (Gradle enforces).
7. Time comes from an injected `java.time.Clock` (wall clock) and, from M3, an injected monotonic time source.

## 4. Build logic

`build-logic/convention` provides:

| Plugin id | Applies |
|---|---|
| `velo.android.application` | AGP app, Compose compiler, SDK levels, Java 17 |
| `velo.android.library` | AGP library, SDK levels, standard test deps |
| `velo.android.library.compose` | library + Compose |
| `velo.android.feature` | library.compose + Hilt + serialization + standard feature deps and test fixtures |
| `velo.hilt` | KSP + Hilt |
| `velo.jvm.library` | Kotlin JVM, Java 17, test deps |

Versions live only in `gradle/libs.versions.toml`.

## 5. Navigation

Type-safe Navigation Compose. Each feature exposes a `@Serializable` destination object, a `NavGraphBuilder` extension and a `NavController.navigateTo…` helper. `:app` assembles `VeloNavHost`. Bottom-tab navigation pops to the start destination with `saveState/restoreState` so each tab keeps its scroll state. From M4, an "active ride" bar above the bottom navigation links back to the live dashboard whenever a ride is running.

## 6. Threading

- `Dispatchers.Main` — UI and ViewModel state.
- `@Dispatcher(IO)` — DataStore, Room, file export.
- `@Dispatcher(Default)` — tracking computations.
- `@ApplicationScope` — app-lifetime work (DataStore scope; later, session finalisation that must outlive a screen).

## 7. Error handling

DataStore read failures fall back to defaults; corrupt files are replaced. Room/IO failures are surfaced as UI error states, never swallowed silently. The tracking engine records gaps rather than inventing data.

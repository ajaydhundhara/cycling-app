# VELO

**Ride More. Go Further.**

VELO is an offline-first personal cycling fitness app for Android. It records rides with GPS and/or Bluetooth cycling sensors, keeps a local history, and turns that history into progress analytics. No account, no backend, no network required.

> **Status:** Milestone 1 (Foundation) complete and verified: debug + release builds, 49 JVM/Robolectric tests passing, Lint with no errors. Ride recording is not yet implemented — see [TASK_STATUS.md](TASK_STATUS.md).

## What works today

- Five-tab app shell (Home, Ride, History, Progress, Profile) plus Settings.
- Dark / Light / System theme, persisted; kilometres or miles; daily and weekly distance goals.
- Home dashboard UI: greeting, date, today's metrics, daily goal progress, weekly distance chart, recent rides, Start cycling. Until rides are stored (Milestone 2) it shows empty states — sample data appears only in Compose previews and tests.
- Ride Preparation with persisted tracking-mode choice (start is disabled until GPS tracking exists).

## Tech stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin 2.4, Jetpack Compose (Material 3, BOM 2026.12.00) |
| Architecture | MVVM + Clean Architecture, Gradle multi-module |
| DI | Hilt 2.61 (KSP) |
| Async | Coroutines + Flow / StateFlow |
| Persistence | DataStore (preferences); Room (rides, Milestone 2) |
| Navigation | Navigation Compose 2.10, type-safe routes |
| Build | Gradle 9.9.3, AGP 9.5.3 (built-in Kotlin), convention plugins in `build-logic/` |
| SDK | compileSdk 37.1, targetSdk 36, minSdk 26 |

## Building

Requirements: JDK 17+ (21 tested) and an Android SDK with platform `android-37.1` and build-tools 37.

```bash
./gradlew assembleDebug
```

```bash
./gradlew test
```

Release build (R8-minified, unsigned until Milestone 8) and lint:

```bash
./gradlew assembleRelease lintDebug
```

Instrumented tests (needs a device or emulator):

```bash
./gradlew connectedDebugAndroidTest
```

## Project layout

```
app/                    Application, MainActivity, navigation shell, app-wide DI
build-logic/convention  Gradle convention plugins (velo.android.*, velo.jvm.library, velo.hilt)
core/model              Pure Kotlin domain models (no Android)
core/common             Unit conversion, formatting, coroutine qualifiers (no Android)
core/design-system      Theme tokens and reusable Compose components
core/datastore          DataStore-backed UserPreferencesRepository
domain/repository       Repository interfaces (no Android)
domain/usecase          Use cases consumed by ViewModels (no Android)
feature/*               Screens + ViewModels: home, ride-setup, ride-history, progress, settings
docs/                   Product and technical documentation
```

Further modules (database, location, bluetooth, tracking, export, map-contract, service) are added in the milestone that needs them. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Documentation

- [Product requirements](docs/PRD.md)
- [Architecture](docs/ARCHITECTURE.md) · [Decisions](DECISIONS.md)
- [Database](docs/DATABASE.md) · [Tracking engine](docs/TRACKING_ENGINE.md) · [Bluetooth](docs/BLUETOOTH.md)
- [UI/UX](docs/UI_UX.md) · [Export](docs/EXPORT.md) · [Testing](docs/TESTING.md)
- [Implementation plan](docs/IMPLEMENTATION_PLAN.md) · [Task status](TASK_STATUS.md) · [Changelog](CHANGELOG.md)

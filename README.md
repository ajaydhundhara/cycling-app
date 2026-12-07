# VELO

**Ride More. Go Further.**

VELO is an offline-first personal cycling fitness app for Android. It records rides with GPS and/or Bluetooth cycling sensors, keeps a local history, and turns that history into progress analytics. No account, no backend, no network required.

> **Status:** Milestones 1–7 are complete and build-verified, and so is the export part of Milestone 8.
>
> **What you can do:**
> - Record a GPS ride with a live dashboard, a persistent notification with Pause/Resume/Finish, and recovery after the app is killed.
> - Use Bluetooth Cycling Speed and Cadence sensors in sensors-only or hybrid rides.
> - See daily, weekly and monthly analytics with goals, charts and personal records.
> - Browse ride history by period, open a ride's details (route shape, speed / altitude / cadence charts) and delete rides.
> - Export rides as GPX 1.1 or CSV through the system file picker.
> - Switch the live dashboard to a high-contrast black-or-white palette for outdoor reading.
> - Build a signed release from a local `keystore.properties`.
>
> **Not done:**
> - A map: the map provider decision is still open, so routes are drawn as shapes without map tiles (DECISIONS O-1, D-037).
> - Battery profiling and a device regression run (protocols in [docs/BATTERY.md](docs/BATTERY.md) and [docs/RELEASE.md](docs/RELEASE.md)).
> - targetSdk 37: reviewed, kept at 36 until it can be run on Android 17 (DECISIONS D-042).
>
> Debug and release builds pass, 424 JVM/Robolectric tests pass, and Lint reports no errors. **Nothing has been tested on a physical device or with any real sensor yet**, and no sensor model is claimed compatible. See [TASK_STATUS.md](TASK_STATUS.md).

## What works today

- Five-tab app shell (Home, Ride, History, Progress, Profile) plus Settings.
- Dark / Light / System theme, persisted; kilometres or miles; daily and weekly distance goals.
- Home dashboard from saved rides: greeting, date, today's metrics, daily goal progress, this week's distance chart, recent rides, Start cycling. Empty states without rides; sample data appears only in Compose previews and tests.
- Progress: daily / weekly / monthly totals in the local calendar (DST and time-zone safe), weighted average speed, goal progress and streaks, distance and average-speed charts, personal records.
- History: rides newest first by local month, filtered by 7 days, 30 days, all or a date range, with weighted totals; interrupted rides marked.
- Ride Details: distance, times, weighted average and max speed, elevation gain, the route drawn to scale (no map), speed / altitude / cadence charts with gaps for pauses, export this ride, delete with confirmation. Reached from History, Home and the finish summary.
- Export: GPX 1.1 routes, ride summary CSV and track point CSV for all rides, a date range or one ride, written with the Storage Access Framework (no storage permission). Output is validated against the official GPX schema and RFC 4180 in tests.
- Ride Preparation with persisted tracking-mode choice, live GPS readiness (permission, precise location, location switch), the location permission flow (including "open settings" after a permanent denial), and wheel circumference from the local database. Start is enabled for GPS-only rides once GPS is ready.
- Local persistence: Room database for rides, GPS track points, the crash-recovery pointer, sensors and bicycle settings; DataStore for preferences.
- Live ride recording: a location foreground service keeps recording with the screen off or in another app. The persistent notification shows distance and time with Pause/Resume/Finish. The live dashboard shows current/average/max speed, distance, moving and elapsed time, elevation gain, and GPS and recording status, with a summary when you finish. An active-ride bar appears on other screens. A ride interrupted by the app being killed is restored, paused, on the next launch or service restart.
- GPS tracking engine: Fused Location at 1 Hz; filtering of inaccurate fixes, GPS jumps, duplicates and stale fixes; Haversine distance; Doppler or derived speed; moving-time hysteresis; monotonic time for every duration; pause/resume; batched transactional writes; recovery after process death.

## Tech stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin 2.4, Jetpack Compose (Material 3, BOM 2026.12.00) |
| Architecture | MVVM + Clean Architecture, Gradle multi-module |
| DI | Hilt 2.61 (KSP) |
| Async | Coroutines + Flow / StateFlow |
| Persistence | Room 2.8 (rides, track points, sensors, bicycle) · DataStore (preferences) |
| Location | Google Play Services Fused Location 21.4 behind a `LocationProvider` interface |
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

Release build (R8-minified) and lint. It is signed when `keystore.properties` exists (copy `keystore.properties.example`; never commit it), otherwise unsigned. See [docs/RELEASE.md](docs/RELEASE.md):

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
core/database           Room database v1 (schemas/ committed), DAOs, repositories
core/location           Fused Location provider, availability, monotonic clock
core/permissions        Compose location-permission helper
core/tracking           RideTrackingEngine state machine (no Android)
service/ride-tracking   Location foreground service, ride notification, RideSessionController
domain/calculation      Haversine, GPS filtering, speed, movement, elevation (no Android)
domain/repository       Repository interfaces (no Android)
domain/usecase          Use cases consumed by ViewModels (no Android)
feature/*               Screens + ViewModels: home, ride-setup, live-ride, ride-history, ride-details, progress, export, settings, sensor-management
docs/                   Product and technical documentation
```

`core:map-contract` is added once a map provider is chosen. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Documentation

- [Product requirements](docs/PRD.md)
- [Architecture](docs/ARCHITECTURE.md) · [Decisions](DECISIONS.md)
- [Database](docs/DATABASE.md) · [Tracking engine](docs/TRACKING_ENGINE.md) · [Bluetooth](docs/BLUETOOTH.md) · [Analytics](docs/ANALYTICS.md)
- [UI/UX](docs/UI_UX.md) · [Export](docs/EXPORT.md) · [Testing](docs/TESTING.md)
- [Implementation plan](docs/IMPLEMENTATION_PLAN.md) · [Task status](TASK_STATUS.md) · [Changelog](CHANGELOG.md)

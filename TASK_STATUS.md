# Task Status

Last updated: 2026-12-06 · Current milestone: **4 — Live Tracking (complete, build-verified, awaiting review)**

| Milestone | Status |
|---|---|
| 1. Foundation | ✅ Complete |
| 2. Database | ✅ Complete (Home/Settings wiring carried forward, see below) |
| 3. GPS Engine | ✅ Complete |
| 4. Live Tracking | ✅ Complete — awaiting review (not verified on a device) |
| 5. Ride History & Details | ⏳ Not started |
| 6. Analytics | ⏳ Not started |
| 7. Bluetooth | ⏳ Not started |
| 8. Export & Release | ⏳ Not started |

## Milestone 4 checklist

- [x] `RideTrackingService`: location foreground service, `startForeground` first in every start, stops itself when no ride is in progress
- [x] Start, pause, resume, finish from the app (`RideSessionController` + use cases) and from the notification
- [x] Persistent, silent ride notification with distance, elapsed time, GPS warnings and problems; Pause/Resume and Finish actions; tap opens the dashboard
- [x] Active session recovery: on app launch (opens the dashboard) and on a `START_STICKY` restart after process death
- [x] `LiveRideViewModel` and the live dashboard; ride summary after finishing; keep-screen-awake preference honoured
- [x] GPS (off / searching / good / weak / lost) and tracking (recording / stopped / paused / restored) indicators
- [x] Active-ride bar in the app shell
- [x] Tests: permission denial, service lifecycle, notification actions, process recreation (activity recreate, sticky restart, launch recovery), session recovery; **195 passing, 0 failing, 0 skipped**; app suite stable over 3 extra clean runs
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors)
- [ ] **On-device verification of screen-locked and app-switched recording**: no device or emulator available. The design follows the platform rules (location foreground service, while-in-use permission granted before start, started from a visible activity), but real delivery under Doze, battery saver and OEM killers has not been observed.
- [ ] BLE and map provider: out of scope (M7, O-1)

## Milestones 2–3 checklist

- [x] Room entities, converters, indexes, foreign keys; schema v1 exported and validated by a test
- [x] Transactional DAOs: start / checkpoint / finish / mark interrupted; cascade delete
- [x] Repositories: rides (+ recovery pointer, D-015), bicycle settings (defaults and validation), sensor devices
- [x] DataStore (from M1) unchanged
- [x] Location permissions: manifest (fine + coarse, no background), Compose request helper, permanent-denial handling, settings shortcuts
- [x] Fused Location Provider (high accuracy, 1 s) behind `LocationProvider`; availability (permission + location switch)
- [x] GPS filtering: invalid, stale, out-of-order, duplicate, inaccurate, jumps (with re-anchor), signal gaps → segments
- [x] Haversine distance, Doppler/derived speed, movement hysteresis, moving time, median max speed, elevation gain
- [x] Monotonic time (`MonotonicClock`) for all durations; wall clock only for timestamps
- [x] Ride state machine: start, pause, resume, finish, recover (typed results; failed writes retried; failed finish retryable)
- [x] Every accepted GPS point preserved with accuracy, speed, altitude, time and segment
- [x] Ride Preparation: real GPS status and fix actions, wheel circumference from Room
- [x] Domain layer independent of Android (`domain:*`, `core:tracking`, `core:model` are JVM modules)
- [x] Tests: **149 passing, 0 failing, 0 skipped** across 16 modules
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors)
- [x] Docs: DATABASE, TRACKING_ENGINE, ARCHITECTURE, TESTING, UI_UX, IMPLEMENTATION_PLAN, DECISIONS (D-014–D-019), README, CHANGELOG
- [ ] On-device verification: no device/emulator; real GPS behaviour and Fused Location are untested on hardware
- [ ] BLE: not in scope (M7)

## Milestone 1 checklist

- [x] Repository assessment (empty repository, new project)
- [x] Gradle wrapper, version catalog, convention plugins
- [x] Module structure (see DECISIONS.md D-003)
- [x] Design system: colours, typography, spacing, shapes, elevation, components
- [x] Navigation: 5 top-level tabs + Settings, type-safe routes, per-tab state restore
- [x] Home dashboard UI: greeting, date, today metrics, daily goal progress, weekly bar chart, recent rides, latest-route placeholder, Start cycling — empty states in production, sample data only in previews/tests
- [x] Ride Preparation skeleton (tracking-mode selection persisted; start disabled)
- [x] History / Progress skeletons
- [x] Profile + Settings: theme, units, goals (validated), keep screen awake, privacy, version
- [x] DataStore preferences (pulled forward from M2)
- [x] Tests: **49 passing, 0 failing** across all 11 modules (JVM unit, ViewModel, Robolectric Compose UI, Hilt navigation)
- [x] Build verification: `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors)
- [x] Documentation set
- [ ] On-device verification (no device/emulator available in the build environment)

## Known gaps / carried forward

- Not covered by automated tests: Android refusing `startForeground` (Robolectric does not enforce it); the notification permission dialog itself.
- No map and no `core:map-contract` yet (D-023); no high-contrast dashboard variant (M8).
- Elevation is shown in metres for imperial users until M6.
- Finishing shows a summary but there is no Ride Details screen yet (M5); History still shows an empty state.
- Home still shows empty states: it is not yet backed by Room (today/weekly need M6 analytics; recent rides come with M5 History).
- The bicycle settings editor in Settings is not built; wheel circumference is shown read-only in Ride Preparation.
- No GMS-less location fallback (open decision O-2).
- Room tests run under Robolectric, not on a device (D-019).
- Fused Location, permission dialogs and the PROVIDERS_CHANGED receiver have been tested only with Robolectric shadows and mocks.

- Instrumented test `AppLaunchTest` compiles but has not been run on a device.
- Settings rows for GPS, sensors, wheel circumference and export are visible but disabled ("Coming in a later update").
- Settings screen doesn't highlight the Profile tab in the bottom bar.
- No release signing configuration (M8).
- Lint runs clean of errors; 6 accepted warnings in `app` (Kotlin 2.5 available — D-001; targetSdk 36 — D-002; `mipmap-anydpi-v26` kept because AAPT does not resolve the adaptive icon without it; `enableOnBackInvokedCallback` ignored below API 33).
- Home "select a metric opens details" is wired only for the goal card (→ Settings); metric drill-downs need Progress analytics (M6). Ride selection routes to History until Ride Details exists (M5).
- Recent-ride route preview shows the map placeholder (map provider decision O-1).
- No CI pipeline configured yet.

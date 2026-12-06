# Task Status

Last updated: 2026-12-06 · Current milestones: **2 — Database and 3 — GPS Engine (complete, build-verified, awaiting review)**

| Milestone | Status |
|---|---|
| 1. Foundation | ✅ Complete |
| 2. Database | ✅ Complete — awaiting review (Home/Settings wiring carried forward, see below) |
| 3. GPS Engine | ✅ Complete — awaiting review (engine not yet started from the UI, D-017) |
| 4. Live Tracking | ⏳ Not started |
| 5. Ride History & Details | ⏳ Not started |
| 6. Analytics | ⏳ Not started |
| 7. Bluetooth | ⏳ Not started |
| 8. Export & Release | ⏳ Not started |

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

- **Start Ride disabled until M4** (D-017): the engine is in the DI graph but no UI or service calls it; `recover()` on app start is wired in M4.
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

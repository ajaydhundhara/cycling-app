# Task Status

Last updated: 2026-12-07 · Current milestone: **8 — Release items (build-verified, awaiting review; battery profiling and device regression not done: no device)**

| Milestone | Status |
|---|---|
| 1. Foundation | ✅ Complete |
| 2. Database | ✅ Complete (carried-forward Home wiring done in M6, wheel editor in M7) |
| 3. GPS Engine | ✅ Complete |
| 4. Live Tracking | ✅ Complete — awaiting review (not verified on a device) |
| 5. Ride History & Details | ✅ Complete — awaiting review (not verified on a device; **no map**, O-1 open, D-037) |
| 6. Analytics | ✅ Complete — awaiting review (not verified on a device) |
| 7. Bluetooth | ✅ Complete — awaiting review (**no real-sensor verification**) |
| 8. Export & Release | ◐ Complete except device-dependent items — awaiting review (battery profiling, device regression, targetSdk 37 not done; D-036, D-042) |

## Milestone 8 release items checklist

- [x] Contrast audit: four palette colours corrected to reach WCAG AA, enforced by `ContrastTest` for all text and container pairs (D-040)
- [x] High-contrast ride screen (≥ 7:1, pure black/white, outlined cards), toggle on the dashboard and in Settings, saved in DataStore (D-040)
- [x] Release signing from `keystore.properties` (not committed); unsigned without it; incomplete file fails the build (D-041)
- [x] Signing verified with a **throwaway key only**: APK (v2 scheme) and AAB verify
- [x] R8: route serializers kept (checked in the mapping); no missing-class rules
- [x] targetSdk desk review for Android 17: kept at 36, which meets the current Play requirement (D-042)
- [x] Static battery review; notification reposts deduplicated (docs/BATTERY.md)
- [x] Polish: tab highlighted on detail screens, elevation in feet for imperial, Location settings row, all remaining compiler warnings fixed (D-043)
- [x] Tests: **424 passing, 0 failing, 0 skipped** (11 new); no Kotlin compiler warnings; lint 0 errors, 6 warnings (version / SDK notices)
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors), no build cache
- [x] Docs: RELEASE.md, BATTERY.md (new); DECISIONS D-040–D-043, O-5; UI_UX; TESTING §5d; IMPLEMENTATION_PLAN; README; CHANGELOG
- [ ] **Battery profiling: not done** (no device). Protocol: BATTERY.md §3. No drain figure is claimed.
- [ ] **Device regression: not done** (no device). Checklist: RELEASE.md §5, TESTING.md §7.
- [ ] **Signed release build never installed or launched.**
- [ ] targetSdk 37: not raised until run on Android 17 (O-5).
- [ ] High contrast not checked in sunlight on a real screen.

## Milestone 5 checklist

- [x] History list: newest first, grouped by local month, weighted totals; interrupted rides marked; rides still recording excluded (D-038)
- [x] Filters on local calendar dates: 7 days, 30 days, All, custom date range (picker; reversed ranges swapped); kept across process death
- [x] `feature:ride-details` (new module): metrics with weighted average speed, max speed, elapsed time, elevation gain; interrupted explanation
- [x] Route preview drawn from stored points without a map provider: to scale, north up, one line per segment (no line across pauses or GPS gaps), start/end markers, antimeridian-safe, simplified to ≤ 800 points (D-037)
- [x] Charts over elapsed time with gaps (never zeros): speed (sensor where present, GPS otherwise, source stated), raw GPS altitude, cadence (D-039)
- [x] Delete with confirmation; cascade removes points and sensor samples; refused while recording or pending recovery; failures reported
- [x] Entry points: History, Home recent rides, "View ride details" after finishing; Export opens with the ride preselected
- [x] Tests: **413 passing, 0 failing, 0 skipped** (42 new), including local-date filters, time-zone change, interrupted/active rides, delete refusal and cascade, route simplification, chart gaps and an end-to-end finish → details → history → delete flow
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors), no build cache
- [x] Docs: ARCHITECTURE, UI_UX, TESTING (§5c), IMPLEMENTATION_PLAN, DECISIONS (D-037–D-039), ANALYTICS, EXPORT, README, CHANGELOG
- [ ] **Map provider decision (O-1): not taken.** It is the user's decision and conflicts with D-008 (no `INTERNET` permission). Routes are shapes without map tiles.
- [ ] Not done (deviations from the plan, D-039): heart-rate chart (no HR data, D-030); Vico (own chart instead); route thumbnail and max speed on History cards
- [ ] **Device verification**: not run (protocol in TESTING.md §7). How the route shape and charts look on real screens has only been checked in previews; no screenshot tests.

Known limitations:
- History loads every counted ride and Ride Details loads all points and samples of one ride; neither is paged. Not profiled with very large histories.
- Altitude chart uses raw GPS altitude (labelled); the elevation-gain value uses the filtered calculation.
- ~~The bottom bar highlights no tab while Ride Details is open.~~ Fixed in M8 (D-043).

## Milestones 6 and 8 checklist

- [x] Daily, weekly and monthly analytics on **local calendar boundaries**: locale week start, DST days of 23 or 25 hours, regrouping after a time-zone change, rides attributed to their local start date (D-031)
- [x] **Weighted average speed** (total distance ÷ total moving time) everywhere; "–" instead of 0 without moving time
- [x] Distance chart (with goal line) and average-speed chart (gaps for periods without rides)
- [x] Personal records: distance, moving time, average speed (≥ 5 km and 10 min), top speed, elevation, best day, week and month, riding streak
- [x] Goal tracking: today and this week with progress, streaks, days met, periods meeting the goal; the monthly view explains there is no monthly goal
- [x] Interrupted rides counted and exported (with their status); rides still recording excluded
- [x] Home backed by saved rides (today, this week, recent rides); closes M2.5
- [x] GPX 1.1 export (tracks, segments, elevation only when known), **validated against the official XSD** in tests
- [x] Ride summary CSV and track point CSV (RFC 4180, locale-independent), **validated with a strict parser** in tests
- [x] Storage Access Framework: create-document picker, no storage permission, streaming writes, partial file removed on failure
- [x] Export scopes: all rides, date range (local midnight, inclusive, DST-safe), one ride; plan preview with blockers (no rides, no route, invalid range, missing ride)
- [x] Tests: **371 passing, 0 failing, 0 skipped** (77 new), covering date boundaries, time-zone changes, DST, interrupted sessions and export correctness
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors), no build cache
- [x] Docs: ANALYTICS (new), EXPORT (rewritten), ARCHITECTURE, UI_UX, TESTING, IMPLEMENTATION_PLAN, DECISIONS (D-031–D-036; O-4 and O-6 resolved), README, CHANGELOG
- [ ] **Device verification**: not run. The real file picker, cloud providers, third-party GPX import and midnight/time-zone behaviour were never observed on hardware (protocol in TESTING.md §7).
- [x] ~~Plan items for M8 not requested~~: done in the M8 release items delivery above, except battery profiling and device regression
- [ ] Not done: bulk export to a folder; exporting sensor samples (cadence); frequency and goal-history charts beyond the goal line
- [x] ~~Milestone 5 not started~~: delivered afterwards (see above).

Known limitations:
- A ride crossing midnight counts entirely on its start day.
- There is no monthly goal.
- Records show dates in the current zone.
- Progress and Home recompute from all saved rides on each change. That is fine for a personal history; it has not been profiled with thousands of rides.

## Milestone 7 checklist

- [x] BLE permissions: `BLUETOOTH_SCAN` (`neverForLocation`) / `BLUETOOTH_CONNECT` on 12+, legacy permissions + location for scanning on 8–11; request, permanent denial, enable Bluetooth
- [x] Device scanning (CSC service filter, 20 s window, merged by address, sorted by signal)
- [x] GATT connections: discovery, CCCD write, optional feature read, serialised operation queue with timeouts
- [x] CSC Measurement decoder (+ Feature), with explicit errors for malformed values
- [x] Wheel revolution processing (uint32 rollover) and crank revolution processing (uint16 rollover), event-time wrap
- [x] Wheel circumference configuration (presets + manual, 1000–3000 mm)
- [x] Speed and cadence calculation from in-payload event times, with stop decay and plausibility limits
- [x] Disconnection and reconnection: exponential backoff 1–30 s, waits for Bluetooth, re-baselines on reconnect
- [x] Hybrid GPS fallback without double counting; sensors-only mode with no fabricated route
- [x] Sensor management UI; sensor status on Ride Setup, the live dashboard and the notification
- [x] Decoder fixtures + replay test. **The fixtures are synthetic** (generated from the spec byte layout and labelled as such), not recorded. A capture log exists to record real ones (BLUETOOTH.md §9).
- [x] Tests: **294 passing, 0 failing, 0 skipped** (99 new)
- [x] Build verification: `clean`, `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors), no build cache
- [x] Docs: BLUETOOTH (rewritten), TRACKING_ENGINE, ARCHITECTURE, UI_UX, TESTING, IMPLEMENTATION_PLAN, DECISIONS (D-024–D-030), README, CHANGELOG
- [ ] **Real compatible sensors: not tested.** No sensor, phone or emulator was available. No hardware compatibility is claimed. Protocol: BLUETOOTH.md §10.
- [ ] Heart-rate sensors: not implemented (not requested for M7; D-030)

Known limitations: sensors-only distance is lost across a notification gap of more than 60 s; hybrid can lose up to one GPS interval at a sensor dropout; a live but wrong sensor cannot be detected; a circumference change applies to the next ride; a sensor forgotten mid-ride stays connected until the ride ends; the sensor pill shows nothing while paused.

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
- [ ] Map provider: out of scope (O-1)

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
- Elevation is shown in metres for all unit systems.
- The bicycle settings editor in Settings is not built; wheel circumference is shown read-only in Ride Preparation.
- No GMS-less location fallback (open decision O-2).
- Room tests run under Robolectric, not on a device (D-019).
- Fused Location, permission dialogs and the PROVIDERS_CHANGED receiver have been tested only with Robolectric shadows and mocks.

- Instrumented test `AppLaunchTest` compiles but has not been run on a device.
- The Settings row for GPS is visible but disabled ("Coming in a later update"); sensors, wheel circumference and export are enabled.
- Settings screen doesn't highlight the Profile tab in the bottom bar.
- No release signing configuration (M8).
- Lint runs clean of errors; 6 accepted warnings in `app` (Kotlin 2.5 available — D-001; targetSdk 36 — D-002; `mipmap-anydpi-v26` kept because AAPT does not resolve the adaptive icon without it; `enableOnBackInvokedCallback` ignored below API 33).
- Home "select a metric opens details" is wired only for the goal card (→ Settings); metric drill-downs need Progress analytics (M6). Recent rides open Ride Details (M5).
- Home's latest-route card still shows the map placeholder; Ride Details draws the route shape (map provider decision O-1 open).
- No CI pipeline configured yet.

# Changelog

All notable changes to VELO are documented here. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added: Milestone 8 release items
- High-contrast ride screen: pure black or white palettes with every text pair ≥ 7:1, outlined cards; toggle on the live dashboard and in Settings, saved as a preference (D-040).
- Release signing from `keystore.properties` (not committed; `keystore.properties.example` added). No file gives an unsigned build; an incomplete file fails the build (D-041).
- docs/RELEASE.md (signing, R8, versioning, release and regression checklists) and docs/BATTERY.md (static power review, device profiling protocol).
- `ContrastTest`: WCAG contrast checks for every text and container pair in all four palettes.

### Changed (M8 release items)
- Palette: four colours adjusted so all text reaches WCAG AA (D-040).
- The ride notification is reposted only when its text changes.
- The bottom bar highlights the tab a detail screen was opened from.
- Elevation is shown in feet for imperial users.
- Settings: "GPS" (disabled) became "Location settings", which opens the system screen.
- targetSdk reviewed for Android 17 and kept at 36 (D-042).
- Fixed all remaining Kotlin compiler warnings.
- Tests: 11 new, 424 total.

### Not done (M8)
- Battery profiling, device regression and launching the signed release build: no device available.

### Added: Milestone 5 (ride history and details)
- History list (`feature:ride-history`): filters 7 days, 30 days, All and a date range on local calendar dates; rides newest first by local month; weighted totals; interrupted rides marked; rides still recording excluded. Filter kept across process death.
- `feature:ride-details` (new): metrics (weighted average speed), the route drawn to scale from stored points without a map, speed / altitude / cadence charts over elapsed time with gaps for pauses and missing data, recording info, export this ride, delete with confirmation.
- `domain:calculation`: `RouteShapeBuilder` (local projection, antimeridian, segment-preserving Douglas–Peucker) and `RideChartsBuilder` (time buckets; sensor speed with GPS fallback; plausibility limits).
- Use cases: observe ride history, observe ride details, delete ride (refused for a ride still recording or pending recovery).
- Design system: `TimeSeriesChart`; `DateRangePickerDialog` (now shared with Export).
- Tests: 42 new (413 total), including local-date filters, time-zone change, interrupted and active rides, deletion cascade and refusal, route simplification and antimeridian, chart gaps, and an end-to-end finish → details → history → delete flow.

### Changed (M5)
- Home's recent rides open Ride Details again.
- The finish summary offers "View ride details", opened on top of History.
- Export can open with one ride preselected (`ExportDestination(rideId)`).
- Decisions D-037–D-039. **O-1 (map provider) is still open**: not decided in M5.

### Added: Milestones 6 and 8 (analytics, goals, records, GPX/CSV export)
- `domain:analytics` (new):
  - Daily, weekly and monthly periods in the local calendar: locale week start, DST-safe days, rides regrouped after a time-zone change, rides attributed to their local start date.
  - **Weighted average speed** (total distance ÷ total moving time).
  - Goal tracking: today and this week, streaks, days met.
  - Personal records: longest ride and moving time, fastest average (≥ 5 km and 10 min), top speed, elevation, best day, week and month, longest riding streak.
  - Completed and interrupted rides count; rides still recording do not.
- Progress screen: summary, goals, a distance chart with a goal line, an average-speed chart with gaps for periods without rides, and records.
- Home is backed by saved rides: today, this week, recent rides.
- `SimpleBarChart` gains a goal line and scale label. New `SimpleLineChart`.
- `core:export` (new): streaming GPX 1.1 writer, RFC 4180 CSV writer, ride summary and track point CSV formats, all locale-independent.
- `core:platform` (new): Storage Access Framework document sink (no storage permission; partial files removed on failure) and a calendar source that follows time-zone, date and locale changes.
- `feature:export` (new): format and scope (all rides, a date range by local calendar days, one ride), a plan preview, and the system "create document" picker. Reached from Profile and Settings.
- Use cases: observe progress, Home summary, plan export, export rides, exportable rides.
- Tests: 77 new (371 total), including validation against the official GPX 1.1 XSD and a strict RFC 4180 parser, DST, time-zone change, date boundaries and interrupted rides.

### Changed (M6/M8)
- Home recent rides are not clickable until ride details exist; they previously led to the empty History tab.
- The History placeholder no longer says "No rides recorded"; it points to Progress and Export.
- Decisions D-031–D-036. O-4 is resolved: own charts, no Vico. O-6 is resolved: the locale's week start.

### Added: Milestone 7 (Bluetooth cycling sensors, CSC)
- `domain:calculation` `csc/`: CSC Measurement / Feature decoder with explicit errors, and wheel and crank revolution processors (uint32 / uint16 counter rollover, uint16 event-time wrap, repeated events, stop decay, plausibility limits, re-baseline after gaps and sensor resets). Speed and cadence come from in-payload event times.
- `RideMetricsProcessor`: GPS-only, sensors-only and hybrid accounting. In hybrid, each interval is credited by exactly one source, GPS takes over when the sensor goes stale, and the sensor resumes after reconnect without double counting.
- `core:bluetooth` (new): Bluetooth availability, CSC scanner, reference-counted connection manager, GATT link with a serialised operation queue, exponential backoff reconnect, and an opt-in `VeloCsc` capture log.
- `core:permissions`: Bluetooth permissions (Android 12+ and legacy), enable-Bluetooth and settings intents.
- Use cases: Bluetooth availability, scan, saved sensors, save / forget, test connection, wheel circumference.
- `feature:sensor-management` (new): scan, test a sensor live, save, forget, wheel circumference presets and manual entry. Reached from Settings, Profile and Ride Setup.
- Ride Setup: real Bluetooth readiness and Start for Sensors-only and Hybrid. Live dashboard: sensor status, speed source, cadence. Notification: sensor warnings.
- Engine: sensor connections, sensor samples (≤ 1/s per device), recovery of sensor rides.
- Foreground service type `connectedDevice` for sensor modes; manifest: `BLUETOOTH_SCAN` (`neverForLocation`), `BLUETOOTH_CONNECT`, legacy `BLUETOOTH` / `BLUETOOTH_ADMIN`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`, `bluetooth_le` not required.
- Synthetic CSC notification fixtures (clearly labelled) and their generator `tools/csc-fixtures/generate_csc_fixtures.py`.
- Tests: 99 new (294 total), all passing.
- **Not verified with any real sensor.** No hardware compatibility is claimed.

### Changed (M7)
- `StartResult.UnsupportedMode` replaced by `NoSensor` and `BluetoothUnavailable` (D-024, supersedes D-018).
- Settings and Profile: Sensors, Bicycle and Wheel rows are enabled.

### Added: Milestone 4 (live ride tracking)
- `service:ride-tracking`: `RideTrackingService`, a location foreground service that keeps recording with the screen locked or in another app. Persistent silent notification (distance, elapsed time, GPS warnings, problems) with Pause / Resume / Finish actions, and a tap that opens the live dashboard. `START_STICKY` restart recovers the ride. If Android refuses the foreground start, an active ride is paused.
- `RideSessionController` port and use cases: start, pause, resume, finish, recover, observe the live ride, observe a ride.
- `feature:live-ride`: `LiveRideViewModel` and the live dashboard (recording/paused/stopped and GPS status, current speed, distance, moving/elapsed time, average/max speed, elevation gain, restored-ride and problem notices, finish confirmation, keep-screen-awake), plus a summary of the saved ride.
- Ride Preparation starts GPS rides: it asks for notification permission (Android 13+, optional), then opens the dashboard; "Open current ride" while one is recording.
- App: active-ride bar, recovery on launch (opens the dashboard), notification deep link.
- Manifest: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`.
- Tests: 46 new (195 total), covering service lifecycle, notification actions, permission denial, process-death recovery, activity recreation and the end-to-end UI flow.

### Changed
- `StartResult`, `TransitionResult`, `FinishResult` and `RecoveryResult` moved from `core:tracking` to `core:model` (DECISIONS D-020).

### Added: Milestones 2 and 3 (local persistence and GPS tracking engine)
- `core:database`: Room schema v1 (`ride_session`, `ride_track_point`, `tracking_state`, `sensor_device`, `ride_sensor_sample`, `bicycle_settings`) with indexes, cascades and the exported schema. Transactional `startRide` / `checkpoint` / `finishRide` / `markInterrupted`. Room repositories for rides, bicycle settings and sensors.
- `domain:calculation`: Haversine, `GpsTrackProcessor` (validity, staleness, duplicates, accuracy, jump detection with re-anchor, signal-gap segments), speed (Doppler/derived), movement hysteresis, median max speed, elevation gain.
- `core:tracking`: `RideTrackingEngine`, a pure-Kotlin state machine (idle/active/paused) using monotonic time, with batched persistence (20 points / 10 s), failed-write retry, a retryable failed finish, and recovery after process death.
- `core:location`: Fused Location provider (high accuracy, 1 s), location availability (permission + switch), `AndroidMonotonicClock`.
- `core:permissions`: location permission request with permanent-denial detection and settings shortcuts.
- Use cases: observe/refresh location availability, observe bicycle settings.
- Ride Preparation: real GPS status with a fix action, re-checked on resume; wheel circumference from Room.
- Manifest: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` (no background location).
- Tests: 100 new tests (149 total), covering calculations, engine, Room (Robolectric), location, permissions, use cases, Ride Preparation and the Hilt graph.

### Changed — Milestone 1 completion pass
- Home dashboard: full UI for today's metrics, daily goal progress, weekly distance bar chart (`SimpleBarChart` in the design system), recent ride cards and latest-route placeholder; sample data in previews only.
- Home exposes `onOpenRide(id)` navigation callback (routes to History until Ride Details exists).
- Theme resolution extracted to `resolveDarkTheme()` and unit tested.
- Tests: added Home, Progress, History, theme palette tests; migrated Compose tests to the `junit4.v2` rule; fixed ViewModel/navigation tests that relied on eager dispatch. All 49 tests pass.
- Removed unused resources flagged by Lint.

### Added — Milestone 1: Foundation
- Gradle multi-module project (Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21) with convention plugins in `build-logic/`.
- Modules: `app`, `core:model`, `core:common`, `core:design-system`, `core:datastore`, `domain:repository`, `domain:usecase`, `feature:home`, `feature:ride-setup`, `feature:ride-history`, `feature:progress`, `feature:settings`.
- VELO design system: dark/light colour schemes from the product palette, typography with tabular-figure metric styles, spacing/shape/elevation tokens, and components (`VeloCard`, `MetricTile`, `MetricValue`, `GoalProgress`, `StatusPill`, `EmptyState`, `SectionHeader`, `VeloPrimaryButton`, `MapPlaceholder`, `SettingsRow`, `SettingsSwitchRow`).
- Five-tab navigation (Home, Ride, History, Progress, Profile) plus Settings, using type-safe Navigation Compose routes.
- Home dashboard skeleton: greeting, local date, daily goal, empty states for ride-derived sections, Start cycling.
- Ride Preparation skeleton: persisted tracking-mode selection, status placeholders, map placeholder; ride start disabled.
- Profile and Settings: theme (System/Light/Dark), units (km/mi), daily and weekly goals with validation, keep-screen-awake, privacy and version info.
- DataStore-backed user preferences (pulled forward from Milestone 2; see DECISIONS.md D-006).
- Splash screen that holds until preferences load (no theme flash), adaptive launcher icon.
- Unit tests (JVM), Robolectric Compose UI and Hilt navigation tests, one instrumented smoke test.

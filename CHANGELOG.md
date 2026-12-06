# Changelog

All notable changes to VELO are documented here. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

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

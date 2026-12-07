# Testing

## 1. Layers

| Layer | Tooling | Where |
|---|---|---|
| Pure logic (calculations, formatting, validation) | JUnit 4 | `src/test` of JVM modules |
| ViewModels | JUnit + kotlinx-coroutines-test + `MainDispatcherRule` + fakes | `src/test` of feature modules |
| DataStore | Real DataStore on a `TemporaryFolder` | `core:datastore` |
| Compose UI, Hilt navigation | Robolectric 4.18 + Compose UI test + Hilt testing | `src/test` (JVM-hosted) |
| Room DAOs, transactions, schema | Robolectric + in-memory Room + `MigrationTestHelper` (D-019) | `core:database` `src/test` |
| Tracking engine | JUnit + virtual time (`TestScope`), fake location/repository, monotonic clock = `testScheduler.currentTime` | `core:tracking` |
| Foreground service, notification, recovery | Robolectric + Hilt with the real service, engine, Room and DataStore; only GPS and the monotonic clock replaced (`@UninstallModules(LocationModule)`) | `app` `src/test` |
| Foreground-service behaviour on Android (screen lock, Doze, OEM killers) | Physical devices | §7 protocol, not yet run |
| Real-world tracking | Manual protocol below | Physical devices |

Compose tests use the `junit4.v2` rule (StandardTestDispatcher): wait for asynchronous work (`waitUntil`) instead of relying on eager execution. ViewModel tests keep a collector on `WhileSubscribed` flows via `backgroundScope`, as the UI does.

Shared test code uses Gradle test fixtures:
- `testFixtures(projects.core.common)`: `MainDispatcherRule`.
- `testFixtures(projects.domain.repository)`:
  - `FakeUserPreferencesRepository`
  - `FakeRideRepository` with `failNextWrite`
  - `FakeLocationProvider` with `emit()`
  - `FakeBicycleSettingsRepository`
  - sensor fakes
  - `FakeCalendarSource`
  - `FakeExportDocumentSink`, which can fail on open or after N characters.
- `testFixtures(projects.core.export)`: `ExportValidation`, an XSD validator using the **official GPX 1.1 schema** plus a strict RFC 4180 parser.

GPS fixes in tests are synthetic sequences built in test code (`Fixes.kt`, engine `rideNorth()`), never shipped in production sources.

## 2. Commands

```bash
./gradlew test                         # all JVM + Robolectric tests
./gradlew :feature:settings:testDebugUnitTest
./gradlew connectedDebugAndroidTest    # needs device/emulator
```

## 3. Milestone 1 coverage

**Execution status (2026-12-06):** all 49 tests pass (`./gradlew test`). The instrumented `AppLaunchTest` compiles but has not run on a device.

| Test | Covers |
|---|---|
| `DayPeriodTest` | Greeting boundaries |
| `UnitConversionsTest` | m/s↔km/h/mph, km/mi round trip, exact mile |
| `MetricFormatterTest` | distance/speed/duration/goal formatting, negative clamping |
| `SetDistanceGoalUseCaseTest` | goal parsing (comma decimals), unit conversion, bounds, no persist on invalid |
| `DataStoreUserPreferencesRepositoryTest` | defaults, round-trip, unknown enum fallback, invalid goal rejection |
| `ComponentsTest` (Robolectric) | MetricTile semantics, GoalProgress >100%, switch row toggling |
| `ThemeTest` (Robolectric) | dark and light palettes match spec §5.1 |
| `ThemeResolutionTest` | System / Light / Dark resolution |
| `HomeUiStateTest` | goal progress ratio (incl. >100%, zero goal), weekly-data detection |
| `HomeScreenTest` (Robolectric) | new-user empty states with no metrics; populated metrics, goal %, chart; ride click id; Start/Edit actions |
| `ProgressScreenTest`, `RideHistoryScreenTest` (Robolectric) | period selector, empty states |
| `HomeViewModelTest` | local date/time across zones and midnight, preference propagation |
| `RideSetupViewModelTest` | tracking mode persisted, start disabled |
| `SettingsViewModelTest` | theme/units/keep-awake, goal editor open/validate/save |
| `MainActivityViewModelTest` | theme loading state |
| `NavigationTest` (Robolectric + Hilt) | all 5 tabs, Start cycling → Ride, Profile → Settings, theme/unit selection |
| `AppLaunchTest` (instrumented) | launch smoke test — **compiled, not yet run on a device** |

## 4. Milestones 2–3 coverage

**Execution status (2026-12-06):** all **149** tests pass (`./gradlew test`), 0 failures, 0 skipped.

| Test | Covers |
|---|---|
| `HaversineTest` | zero distance, 1° on equator and meridian, Berlin–Paris, symmetry, antimeridian short way, antipodal points (no NaN), metre-scale accuracy, coordinate validation |
| `SpeedCalculatorTest` | speed from distance and monotonic interval, Doppler preferred when accurate, derived fallback when missing/unreliable, plausible-range clamp, average = distance ÷ moving time |
| `MovementAndElevationTest` | start/stop hysteresis, sustained stop delay and its cancellation, elevation dead band and climbs/descents, median-of-3 max speed and full-window rule |
| `GpsTrackProcessorTest` (19) | steady ride totals, first-fix anchor, stationary jitter adds nothing, stop delay, invalid/stale/out-of-order/duplicate/inaccurate rejection, stricter first fix, single jump rejected, persistent jump re-anchors, small displacement is not a jump, signal-gap and pause segments not bridged, derived speed, speed spike vs max speed, elevation, restore, signal states |
| `RideTrackingEngineTest` (18) | start with recovery pointer, live metrics, finish with all points, batching by time and by count, pause/resume (elapsed runs, moving stops, new segment), invalid transitions, Bluetooth modes unavailable, no permission → nothing created, resume with location problems stays paused, rejected fixes not stored, signal loss not bridged, failed batch write retried, failed finish kept PAUSED and retried, process death → recover PAUSED with gap, nothing to recover, missing-ride pointer cleared, elapsed ticks before first fix |
| `RoomRideRepositoryTest` (12) | full round trip incl. nulls, ordered points and segments, checkpoint/finish transactions, rollback on missing ride, foreign-ride points rejected, status filter and ordering, date range bounds, interrupted, cascade delete, 10 000-point batch |
| `SchemaAndDeviceTest` (6) | required indexes, column storage types, v1 schema validation, bicycle defaults/validation, sensor upsert, SET NULL on sensor delete, unique address |
| `LocationTest` (Robolectric) | `Location` → sample mapping incl. missing fields, availability from permissions + switch, start refused without permission / with location off |
| `LocationPermissionResultTest` | precise / approximate / denied / permanently denied classification; only foreground permissions requested |
| `LocationAndBicycleUseCasesTest` | availability distinct emissions, refresh delegation, bicycle defaults/updates |
| `RideSetupViewModelTest` (6) | readiness for each permission/switch state, permanent denial, resume refresh, wheel circumference, start disabled |
| `RideSetupScreenTest` (Robolectric, 5) | status text and the right action button per state, Start disabled, wheel value |
| `DependencyGraphTest` (Robolectric + Hilt) | production graph provides engine (singleton), Fused provider, Room repositories, monotonic clock |

## 5. Milestone 4 coverage

**Execution status (2026-12-06):** all **195** tests pass (`./gradlew test`), 0 failures, 0 skipped. The app suite was run 3 more times from scratch (no build cache) to check for flakiness: 24/24 each time.

| Test | Covers |
|---|---|
| `RideNotificationTest` (Robolectric, 6) | notification wording per state, units, GPS warnings only while recording, ongoing flag, channel, Pause/Resume/Finish service intents |
| `RideTrackingServiceTest` (Robolectric + Hilt, 9) | start → foreground service with notification; recording continues with no activity; notification Pause/Resume/Finish (location stops while paused, ride COMPLETED, pointer cleared, service stops and removes foreground); resume refused without location is explained; **permission denied / approximate only → no ride, no service**; **sticky restart after process death recovers PAUSED** with stored totals, elapsed incl. gap, no GPS until resume; restart with nothing to recover stops; recover from app restarts the service |
| `LiveRideFlowTest` (Robolectric + Hilt, real UI, 5) | Ride Setup → Start → dashboard + service; active-ride bar leads back; **activity recreation keeps the dashboard and the ride**; pause/resume/finish → summary from Room → Home; denied location keeps Start disabled |
| `MainActivityViewModelTest` (4) | **recovery runs on launch** and opens the dashboard when a ride was recovered; notification tap request; units |
| `LiveRideViewModelTest` (7) | idle/riding/finished states, units and keep-awake, commands, location problem on resume, summary after finish (also when finished from the notification), failed finish message |
| `LiveRideScreenTest` (Robolectric, 6) | metrics and status text, pause, finish confirmation, recovered notice, GPS-lost and save-failed notices, imperial units, no-ride state |
| `RideSetupViewModelTest` (12), `RideSetupScreenTest` (8) | start enablement per mode/readiness, start → open dashboard once, permission denied at start, refusal without permission, ride in progress, failing start |
| `NotificationPermissionTest` | asked only on Android 13+ when not granted |

Not covered by automated tests: Android refusing `startForeground` (Robolectric does not enforce foreground-service start rules); the notification-permission dialog itself (pre-granted in tests); real background delivery of Fused Location with the screen off.

## 5a. Milestone 7 coverage (Bluetooth / CSC)

**Execution status (2026-12-06):** all **294** tests pass (`clean … test --no-build-cache`), 0 failures, 0 skipped. `lintDebug`: 0 errors. The 4 InlinedApi warnings are compile-time constants used behind SDK checks.

| Test | Covers |
|---|---|
| `CscDecoderTest` | wheel-only, crank-only, combined, reserved flag bits, trailing bytes, empty / truncated values, feature bits, hex helper |
| `RevolutionProcessorTest` | speed and cadence maths, uint32 wheel and uint16 crank rollover, event-time wrap, repeated events, stop decay, invalid event time, implausible values, sensor reset, gaps > 60 s, circumference |
| `CscFixtureReplayTest` | replays the 7 fixtures in `src/test/resources/csc` (**synthetic**, see BLUETOOTH.md §9) against expected distance / speed / cadence |
| `RideMetricsProcessorTest` | GPS-only parity, sensors-only, hybrid fallback when the sensor goes stale, **no double counting** on return, epoch reset on reconnect, pause re-baseline, multi-device takeover, cadence, recovery |
| `RideTrackingEngineSensorTest` (9) | start rules (no sensor, no speed sensor, Bluetooth unavailable, hybrid with Bluetooth off), hybrid fallback + reconnect (expected 266 m / 42 points), cadence, pause, malformed notifications counted, recovery reconnects, sensor forgotten mid-ride |
| `ReconnectPolicyAndQueueTest`, `AndroidSensorConnectionManagerTest` (Robolectric) | backoff sequence and cap, GATT queue serialisation / timeout / failPending, links shared between clients until the last release, Bluetooth off/on, missing connect permission, notification forwarding |
| `SensorUseCasesTest` | scan merging (repeated advertisements, name kept), save with the sensor's own capabilities, saved sensors with connection status, forget, test-connection lifecycle, wheel circumference range |
| `BluetoothPermissionTest` | permissions per API level and purpose, result classification |
| `SensorManagementViewModelTest`, `SensorManagementScreenTest` | scan window and errors, test connection, save once capabilities are known, forget confirmation, wheel presets and validation, Bluetooth states, compatibility note |
| `RideSetupViewModelTest` / `RideSetupScreenTest` (updated) | readiness per mode, hybrid warns but starts, sensors-only blocked with reason and action |
| `LiveRideScreenTest` (updated) | sensor pill, speed source, cadence tile, missing-sensor notice |
| `RideNotificationTest` (updated) | sensor warnings only while recording; foreground types per mode |
| `DependencyGraphTest` (updated) | Bluetooth bindings resolve in the production Hilt graph; one shared connection manager |

**Not covered, and not verifiable here:** the real Android Bluetooth stack (`GattSensorLink` and `AndroidSensorScanner` callbacks run only on a device), **any real sensor**, Android refusing a `connectedDevice` foreground start, and battery cost of reconnect backoff. See BLUETOOTH.md §10.

## 5b. Milestones 6 and 8 coverage (analytics, export)

**Execution status (2026-12-06):** all **371** tests pass (`clean … test --no-build-cache`), 0 failures, 0 skipped. 77 tests are new. `lintDebug`: 0 errors.

| Test | Covers |
|---|---|
| `RideTotalsTest` (5) | **weighted average speed** (not the mean of averages), distance without moving time, max/elevation, bad stored values, **interrupted counted / active and paused excluded** |
| `CalendarBoundaryTest` (10) | **local midnight vs UTC**, ride crossing midnight, **locale week start** (Mon/Sun), month end and **leap day**, week spanning new year, **DST spring-forward (23 h) and fall-back (25 h, repeated hour)**, day starting in a DST gap (Santiago), **time-zone change regroups the same rides**, rides recorded while travelling |
| `ProgressReportTest` (8) | bucket counts and order, real zeros and null speed for empty periods, weighted period speed, interrupted rides in goals/records, goal status, streaks, days met, zero goal |
| `PersonalRecordsTest` (6) | ride records, average-speed eligibility, ties, best day/week/month on local dates, streak, rides without data |
| `AnalyticsUseCasesTest` (3) | progress updates on new rides, **regroups on a zone change**, goal changes; Home summary (today, locale week, newest rides, active ride excluded) |
| `GpxWriterTest` (8) | **XSD-valid** single and multi-track GPX, segments, no invented `<ele>`, escaping, **German locale** decimals, longitude 180, invalid points skipped, validator rejects invalid GPX |
| `CsvWriterTest` (6) | quoting and escaping, locale-independent fixed-point numbers, UTC/offset timestamps across DST, summary and track rows, empty cells for missing values |
| `ExportUseCasesTest` (10) | **date range on local midnight, inclusive**, **DST fall-back range (25 h)**, range follows the current zone, blockers, **interrupted exported with status, active not**, single-ride GPX valid with segments, sensor-only rides blocked or skipped, multi-ride track CSV order, **write failure removes the document**, file names |
| `SafExportDocumentSinkTest` (Robolectric, 4) | UTF-8 without BOM and truncation, open failure, IO failure, cancellation propagated |
| `AndroidCalendarSourceTest` (Robolectric, 2) | zone, minute truncation, locale week start; **time-zone broadcast emits the new zone** |
| `HomeViewModelTest` (4), `ProgressViewModelTest` (2), `ProgressScreenTest` (5) | Home from rides with weighted average; period selection kept across recreation; summary, goals, charts' spoken values, records, monthly no-goal text |
| `ExportViewModelTest` (4), `ExportScreenTest` (4) | plan follows the selection, picker cancelled writes nothing, incomplete scopes, reversed range, failure message; plan card, blockers, choices |
| `LiveRideFlowTest` (updated), `DependencyGraphTest` (updated) | a finished ride appears on Home and in Progress (real Room + Hilt); calendar and export sink bindings |

**Not covered:**
- The real system file picker and document providers, including cloud providers that upload on close (Robolectric writes to `file://` URIs).
- Importing exported GPX into third-party apps.
- Time-zone and midnight behaviour on a device.

## 5c. Milestone 5 coverage (history, ride details)

**Execution status (2026-12-07):** all **413** tests pass (`clean … test --no-build-cache`), 0 failures, 0 skipped. 42 tests are new (the old History placeholder test was replaced). `lintDebug`: 0 errors.

| Test | Covers |
|---|---|
| `RouteShapeTest` (6) | no valid points → no shape, projection keeps ground proportions (60°N), segments stay separate and invalid points are skipped, **antimeridian crossing**, single point, **10 800-point ride simplified within budget** keeping segment ends and extent |
| `RideChartsTest` (7) | empty charts without duration or data, **gaps for pauses (no zeros)**, derived GPS speed within a segment but **never across segments**, implausible values dropped, **sensor speed wins, GPS fills dropouts**, coasting cadence counted, sensors-only ride, samples outside the ride ignored |
| `RideHistoryUseCasesTest` (8) | **7 / 30 days on local dates** (23:59 vs 00:01), interrupted listed and **active excluded**, all and custom ranges (reversed swapped), **local month sections**, **weighted totals**, **time-zone change regroups and moves the window**, "no rides yet" vs "none in this period", details (route, charts, counts), **delete cascades and details then report not found**, sensors-only details end at the last sample, **active / paused / recovery-pending rides are never deleted** |
| `RideHistoryViewModelTest` (2), `RideHistoryScreenTest` (6) | default filter and switching; custom range kept across process recreation; month headings, weighted summary, spoken ride card opens the ride, interrupted and mode labels, filter chips, custom range label, both empty states, imperial units |
| `RideDetailsViewModelTest` (4), `RideDetailsScreenTest` (8) | load and **delete after confirmation**; refused while recording (message, no deletion); **database failure reported, ride kept**; missing or malformed id; metrics with weighted average, route description and stretches, chart sources, sensors-only and no-data explanations, **delete dialog cancel/confirm**, export and back actions, no delete/export while recording, snackbar acknowledged once, not-found |
| `ExportViewModelTest` (+1) | opened from Ride Details: the ride is preselected; a malformed id falls back to all rides |
| `LiveRideFlowTest` (+1), `NavigationTest` (updated) | **finish → View ride details → Back to History (read from Room) → open → delete → "No rides yet"**, ride gone from Room; History tab empty state |

**Not covered:**
- How the route shape and charts look on real screens (no screenshot tests; previews only).
- Performance with thousands of rides or very long rides on a device: History loads all counted rides; Ride Details loads all points and samples of one ride on a background dispatcher.
- Talkback on a device.

## 5d. Milestone 8 release items coverage

**Execution status (2026-12-07):** all **424** tests pass (`clean … test --no-build-cache`), 0 failures, 0 skipped; 11 are new. `lintDebug`: 0 errors. No Kotlin compiler warnings.

| Test | Covers |
|---|---|
| `ContrastTest` (5, new) | **every text colour on every background, surface and dialog colour ≥ 4.5:1** in light and dark; button and container pairs; **≥ 7:1 in both high-contrast palettes**; high-contrast backgrounds are pure black / white |
| `ThemeTest` (+1, updated) | corrected palette values; high-contrast palettes selected by `VeloTheme(highContrast = true)` |
| `DataStoreUserPreferencesRepositoryTest` (updated) | `highContrastRide` round trip |
| `SettingsViewModelTest` (updated) | high-contrast preference saved |
| `LiveRideViewModelTest` (+1) | dashboard toggle saves the preference and the Riding state follows it |
| `LiveRideScreenTest` (+2) | high-contrast dashboard renders with the toggle on; toggle reports the new value |
| `RideNotificationTest` (+1) | changes the notification does not show give **equal content**, so the service skips the repost |
| `MetricFormatterTest` (+1) | elevation in metres and feet, negative altitudes not clamped |
| `NavigationTest` (updated) | Settings keeps the **Profile tab highlighted** |

Build-only checks (not unit tests): signed APK and AAB with a throwaway key verified with `apksigner` and `jarsigner`; an incomplete `keystore.properties` fails the build; no file gives an unsigned build; R8 mapping keeps the route serializers.

**Not covered:** contrast in sunlight on a real screen; the signed release build running; battery drain (docs/BATTERY.md); Android 17 with targetSdk 37.

## 6. Planned (per spec §14)

Unit: HR decoding (deferred, D-030).
Integration: migrations from v1 onward, service ↔ UI, sensor disconnect/recovery on hardware, service-restart session restoration.

## 7. Real-device protocol (from M4, not yet run)

For each: start a ride, perform the condition for ≥ 5 min, finish, compare distance/time against a reference device, inspect the route and logs.

Screen locked · app backgrounded · GPS disabled mid-ride · poor reception (urban canyon / tunnel) · battery saver on · Bluetooth disabled mid-ride · sensor out of range and back · airplane mode / no internet · process killed (`adb shell am kill`) · device restart during ride · Android 8, 12, 14, latest; at least one aggressive-OEM device (Samsung/Xiaomi).

**Analytics and export (M6/M8), not yet run:**
- Home and Progress roll over at local midnight with the app open.
- Change the time zone in system settings: today and this week regroup.
- Change the device language to one with a Sunday week start.
- Export GPX, summary CSV and track-point CSV to device storage and to a cloud provider (e.g. Drive), using each scope.
- Open the GPX in at least two third-party apps.
- Open the CSVs in a spreadsheet using a comma-decimal locale.
- Cancel the picker; revoke storage during an export (e.g. remove the SD card): the partial file must be removed.

**Release (M8), not yet run:** the regression checklist in RELEASE.md §5 on the signed release build, and the battery protocol in BATTERY.md §3.

**History and ride details (M5), not yet run:**
- Record a GPS ride with a pause and a ride through a tunnel: the route shape shows separate stretches, the speed chart shows gaps.
- Compare the route shape with the same GPX opened in a mapping app.
- Hybrid ride with a sensor switched off mid-ride: the speed note says sensor and GPS; cadence gap while off.
- Sensors-only ride: no route, speed and cadence charts.
- Filters around local midnight and after a time-zone change; Dates filter in a Sunday-week locale.
- Delete a ride; confirm Home, Progress and Export no longer include it.
- History with several hundred rides: scrolling stays smooth.
- TalkBack: ride cards, charts and the route are read as one phrase each.

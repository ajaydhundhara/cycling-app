# Implementation Plan

## 0. Repository assessment (2026-12-06)

- The repository was **empty** (no commits, no files) on branch `claude/dazzling-sagan-j4k75g`. VELO is a new project; nothing existing was overwritten.
- Build environment: JDK 21, no Android SDK preinstalled (installed command-line tools, platforms 36/37.0/37.1, build-tools 37.0.0). No KVM → no emulator; instrumented tests can only be compiled.
- Network reachable for Google Maven, Maven Central, Gradle Plugin Portal (Maven Central intermittently rate-limits, HTTP 429; builds retry).

## 1. Technical risks

| Risk | Impact | Mitigation |
|---|---|---|
| Fused Location requires Google Play Services | No tracking on GMS-less devices | `LocationProvider` interface; propose `LocationManager` fallback (DECISIONS O-2) |
| OEM background killing / battery saver | Gaps or lost rides | Foreground service with correct type, batched persistence + `tracking_state` recovery, real-device test matrix, in-app guidance for OEM battery settings |
| Android 14+ foreground-service rules | Crash on `startForeground` | Start only from visible UI after permission grant; declare `foregroundServiceType="location|connectedDevice"` and matching `FOREGROUND_SERVICE_*` permissions |
| GPS noise (urban canyons, tunnels, cold start) | Inflated distance / max speed | Accuracy gate, jump detection, median max-speed, segment breaks, no interpolation |
| BLE quirks (rollover, duplicate events, GATT queueing, Android 12 permissions) | Wrong speed/cadence, dropped connections | Rollover-safe maths, event-time based deltas, serialized GATT queue, backoff reconnect |
| Process death mid-ride | Data loss | Batched writes (≤ ~10 s loss), transactional finalise, recover() on start |
| DST / time-zone changes in analytics | Wrong daily/weekly totals | Store UTC; bucket with `ZoneId.systemDefault()` at query time; DST tests |
| Live dashboard recomposition cost | Battery, jank | Narrow state slices, `derivedStateOf`, conflated 1 Hz UI flow |
| No device in CI | Unverified runtime behaviour | Robolectric for UI; explicit manual device protocol; report unverified items honestly |
| Toolchain churn (AGP 9, compileSdk 37.1) | Build breaks | Versions pinned in catalog; conventions centralised in build-logic |

## 2. Milestones and task breakdown

### M1 Foundation — ✅ complete
Gradle + catalog + convention plugins · module skeleton · design system · 5-tab navigation + Settings · Home/Ride/History/Progress/Profile/Settings skeletons · DataStore preferences (D-006) · tests · docs.

### M2 Database — ✅ complete (see notes)
1. `core:database`: Room entities (DATABASE.md §3), converters, DAOs with Flow queries, indexes, FK cascades, `exportSchema`.
2. Repository interfaces in `domain:repository` (`RideRepository`, `SensorDeviceRepository`, `BicycleSettingsRepository`, `TrackingStateRepository`) + Room implementations.
3. Batch insert APIs; transactional `finalizeRide`.
4. Bicycle settings (wheel circumference) wired into Ride Preparation and Settings.
5. Home "Today" and recent rides backed by Room (empty until rides exist).
6. Tests: DAO + repository (instrumented and Robolectric), migration test harness (v1 baseline), Room schema committed.
7. Add Android Lint to CI tasks.

### M3 GPS engine — ✅ complete (see notes)
1. `core:permissions` (location, notification) with rationale + denial flows.
2. `core:location`: `LocationProvider` over Fused Location; GPS availability (provider enabled, permission state).
3. `domain:calculation`: Haversine, speed, filters, jump detection, movement state, moving time.
4. `RideTrackingEngine` state machine (in-process, not yet a service), `MonotonicClock`.
5. Ride Preparation shows real GPS status and enables Start for GPS mode.
6. Exhaustive unit tests for the pipeline with recorded/synthetic fix sequences (test-only data).

**M2/M3 delivery notes.** Done: steps M2.1–3 and M2.6, plus M3.1–4 and M3.6. Changes to the plan:
- `TrackingStateRepository` was folded into `RideRepository` for transactional atomicity (D-015).
- Database tests run under Robolectric (D-019).
- M3.5: GPS status is real, but Start stays disabled until M4 (D-017).

Not done, carried forward:
- M2.4: bicycle settings are shown read-only in Ride Preparation; the Settings editor is not built.
- M2.5: Home is still not backed by Room. It needs the analytics buckets (M6) for today/weekly; recent rides can be wired in M5 with History.
- M2.7: there is no CI.
- Notification permission moves to M4 together with the service that needs it.

### M4 Live tracking — ✅ complete (see notes)
`service:ride-tracking` foreground service + notification actions · persistence batching + `tracking_state` · `recover()` · `feature:live-ride` dashboard (high contrast, keep-awake) · active-ride bar in app shell · `core:map-contract` + placeholder renderer · service/lifecycle integration tests · real-device protocol run.

**M4 delivery notes.** Done: service + notification actions, recovery on launch and sticky restart, live dashboard with keep-awake, active-ride bar, Ride Setup start flow with notification permission, Robolectric integration tests. Not done: `core:map-contract` (D-023, excluded with map work), high-contrast variant (M8), **real-device protocol** (no device available; screen-lock / app-switch / OEM-kill behaviour is untested on hardware).

### M5 History & details — ✅ complete (see notes; delivered last, D-025)
History list with filters (7/30 days/custom) · `feature:ride-details` · route preview drawing from stored points (provider-independent Canvas) · Vico charts (speed, elevation, cadence, HR) · delete with confirmation · map provider decision (O-1).

**M5 delivery notes.** Done:
- History list: 7 days, 30 days, All and a date range, on local dates; month groups; weighted totals; interrupted rides marked; active rides excluded (D-038).
- `feature:ride-details`: metrics, route shape drawn to scale without a map, speed / altitude / cadence charts with gaps, delete with confirmation (refused while recording), export with the ride preselected.
- Entry points: History, Home's recent rides, and "View ride details" after finishing a ride.
- `domain:calculation` gains `RouteShapeBuilder` (projection, antimeridian, Douglas–Peucker) and `RideChartsBuilder` (time buckets, sensor/GPS speed choice).

Changes to the plan:
- Own `TimeSeriesChart` instead of Vico (D-039, consistent with D-033).
- No heart-rate chart: no heart-rate data is recorded (D-030).
- History cards have no route thumbnail and no max speed (D-037, D-039).
- **The map provider decision (O-1) was not taken**: it is the user's call and conflicts with D-008 (no `INTERNET`). The route is a shape without a map (D-037).

Not done: device verification (TESTING.md §7); performance with very large histories; a map.

### M6 Analytics — ✅ complete (see notes)
`domain:analytics`: daily/weekly/monthly buckets (local zone, locale week start), totals, distance/moving-time averages, elevation gain, goal completion, personal records · Progress screen charts · Home weekly chart and goal progress · DST tests.

**M6 delivery notes.** Done:
- `domain:analytics` with daily, weekly and monthly buckets, using the local zone and the locale's week start.
- Weighted average speed, goal tracking with streaks, and personal records.
- The Progress screen, with distance and speed charts.
- Home backed by Room. This also closes the M2.5 carry-forward for today, the week and recent rides.
- Tests for DST, zone changes, interrupted rides, date boundaries and leap days.

Changes to the plan:
- Own Canvas charts instead of Vico (D-033).
- No monthly goal (D-032).
- Rides belong to their local start date (D-031).

Not done: frequency and goal-history charts beyond the distance chart's goal line; DST and zone-change behaviour have not been observed on a device.

### M7 Bluetooth — ✅ complete (see notes; implemented before M5/M6 at the user's request, D-025)
`core:bluetooth`: permissions, scan, connect, GATT queue, CSC/HR decoding, rollover, reconnection · `feature:sensor-management` · sensor-only and hybrid modes in engine · tests for decoding and fallback.

**M7 delivery notes.** Done: BLE permissions (12+ and legacy), CSC scanning, GATT connection with a serialised operation queue, CSC Measurement/Feature decoding, wheel and crank revolution processing with uint32/uint16 counter rollover and event-time wrap, speed and cadence, configurable wheel circumference, disconnect/reconnect with backoff, sensors-only and hybrid modes with GPS fallback and no double counting, the sensor management UI, sensor status on Ride Setup, the live dashboard and the notification, and fixture-driven decoder tests. Changes to the plan:
- Heart rate is not implemented (D-030).
- Reconnection uses explicit backoff instead of `autoConnect = true` (D-028).
- The live timeout is 5 s rather than 3 s, to tolerate sensors that notify every 1–2 s.

Not done:
- **Real-sensor verification**: no hardware was available. BLUETOOTH.md §10 is the protocol.
- **Recorded fixtures**: all fixtures are synthetic. The capture path exists (BLUETOOTH.md §9).
- ~~Showing stored sensor samples needs ride details~~: done in M5 (speed and cadence charts).

### M8 Export & release — ◐ complete except device-dependent items (battery profiling, device regression)
`core:export` GPX/CSV writers + validation tests · SAF flows (`feature:export`) · UI polish, high-contrast review · battery profiling · R8 release config + signing via `keystore.properties` (not committed) · targetSdk review (O-5) · full regression.

**M8 delivery notes (export scope, as requested).** Done:
- `core:export` with GPX 1.1 and two RFC 4180 CSVs, validated against the official XSD and a strict parser.
- `core:platform` SAF document sink.
- `feature:export` with all, date-range (local calendar boundaries) and single-ride scopes.
- Export rows enabled in Profile and Settings.

Changes to the plan:
- One file per export, no `OpenDocumentTree` bulk export (D-034).
- Extra CSV columns (D-035).

**M8 release items (second delivery).** Done:
- Contrast audit with palette fixes and a high-contrast ride screen (D-040).
- Release signing from `keystore.properties`, verified with a throwaway key; R8 checked (D-041, docs/RELEASE.md).
- targetSdk desk review: kept at 36 (D-042).
- Static battery review, with one fix: notification updates deduplicated (docs/BATTERY.md).
- Polish: tab highlighting on detail screens, elevation in feet, Location settings row (D-043).

Not done (need a device):
- Battery profiling: protocol in docs/BATTERY.md §3.
- Device regression: checklist in docs/RELEASE.md §5 and TESTING.md §7.
- Raising targetSdk to 37 (D-042).
- Launching the signed release build.
- Trying the picker and cloud providers on a device.

## 3. Recommended versions (pinned in `gradle/libs.versions.toml`)

AGP 9.5.3 · Gradle 9.9.3 · Kotlin 2.4.21 · KSP 2.3.15 · Compose BOM 2026.12.00 · Hilt 2.61 · Navigation 2.10.2 · Lifecycle 2.11.1 · Activity 1.13.0 · Core 1.19.1 · DataStore 1.3.0 · Coroutines 1.11.0 · Serialization 1.13.0 · Robolectric 4.18.1 · MockK 1.14.13 · Turbine 1.2.1.
Added: Room 2.8.5 (M2), play-services-location 21.4.0 (M3). Vico is not used (D-033). No dependency was added in M6/M8.

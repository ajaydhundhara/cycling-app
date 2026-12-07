# Architecture Decision Log

Each entry records the context, the decision, alternatives considered, and consequences. Fixed product decisions (spec §3) are not repeated unless implementation required an interpretation.

Status values: **Accepted**, **Proposed** (needs review), **Superseded**.

---

## D-001 Build toolchain: AGP 9.5.3, Gradle 9.9.3, Kotlin 2.4.21 — Accepted (M1)

**Context.** New project in December 2026. AGP 9 compiles Kotlin itself ("built-in Kotlin") and changes the DSL (`compileSdk { release(..) }`).
**Decision.** Latest stable AGP 9.5.3 on Gradle 9.9.3; Kotlin 2.4.21 (KGP placed on the root classpath overrides AGP's bundled 2.2.10); KSP 2.3.15; JVM bytecode target 17.
**Rejected.** AGP 8.x — would need migrating soon after and current AndroidX releases already require compileSdk 37.1. Kotlin 2.5.0 — released very recently; 2.4.x is the safer baseline.
**Consequences.** The `org.jetbrains.kotlin.android` plugin is *not* applied. Convention plugins use `ApplicationExtension`/`LibraryExtension` directly.

## D-002 SDK levels: compileSdk 37.1, targetSdk 36, minSdk 26 — Accepted (M1)

**Context.** AndroidX (hilt-navigation-compose 1.4, core 1.19, activity 1.13, …) declares `minCompileSdk` 37.1 in AAR metadata.
**Decision.** compileSdk 37 minor 1. targetSdk stays 36 until the Android 17 behaviour changes (foreground service, BLE, location) are reviewed against the tracking service — revisit in Milestone 4/8. minSdk 26 (Android 8.0): `java.time` without desugaring, adaptive icons, notification channels, stable BLE APIs; covers the vast majority of active devices.
**Rejected.** minSdk 24 — requires core library desugaring for `java.time` and more foreground-service branches for little reach.

## D-003 Modules are created when they get code — Accepted (M1)

**Context.** Spec §6 recommends a full module tree.
**Decision.** Follow that tree, but add each module in the milestone that first gives it real code. Milestone 1 creates `core:{model,common,design-system,datastore}`, `domain:{repository,usecase}`, and the five navigation feature modules. Planned: `core:database` (M2), `core:location`, `core:permissions`, `domain:calculation` (M3), `core:tracking`, `service:ride-tracking`, `core:map-contract`, `feature:live-ride` (M4), `feature:ride-details` (M5), `domain:analytics` (M6), `core:bluetooth`, `feature:sensor-management` (M7), `core:export`, `feature:export` (M8).
**Rejected.** Creating all ~25 modules up front: empty modules slow configuration and invite speculative abstractions (spec rule 8).

## D-004 Repository implementations live in their data-source module — Accepted (M1)

**Decision.** Interfaces in `domain:repository` (pure Kotlin). Implementations in the module owning the storage technology (`core:datastore` now, `core:database` in M2) and bound with Hilt `@Binds` there.
**Rejected.** A separate `core:data` module — an extra hop with no current benefit. Revisit if a repository ever needs to combine Room and DataStore.
**Dependency rule.** `feature:*` → `domain:usecase` → `domain:repository` → `core:model`. Features never depend on data modules; only `:app` sees implementations (for DI).

## D-005 Use cases are thin and only added when they carry logic or form a boundary — Accepted (M1)

ViewModels talk only to use cases (spec §6 rule 2). Simple pass-through preferences are grouped in `UpdateDisplayPreferencesUseCase` instead of one class per setter; validated writes (e.g. `SetDistanceGoalUseCase`) get their own class.

## D-006 DataStore preferences pulled into Milestone 1 — Accepted (M1)

**Context.** The Settings skeleton (M1) includes theme selection, which is pointless without persistence; DataStore is listed under M2.
**Decision.** Implement the DataStore-backed `UserPreferencesRepository` in M1 (theme, units, goals, keep-awake, preferred tracking mode). Room and everything else in M2 is untouched.
**Consequences.** M2 scope shrinks by the DataStore item; M2 still owns BicycleSettings (Room) and migration tests.

## D-007 Navigation Compose 2.x with type-safe routes — Accepted (M1)

**Decision.** `androidx.navigation:navigation-compose` 2.10 with `@Serializable` route objects. Each feature exposes `NavGraphBuilder.xxxScreen()` and `NavController.navigateToXxx()`; `:app` owns the graph. Top-level tabs use save/restore state.
**Rejected.** Navigation 3 — the spec names Navigation Compose, and Nav 2 is the stable, well-understood choice. Revisit only if a concrete need appears.

## D-008 Offline-only, no backup of personal location data — Accepted (M1)

**Decision.** No `INTERNET` permission. `allowBackup=false` and data-extraction rules exclude all domains: ride history is precise location data and the app has no account to restore it to. Export (M8) is the user-controlled way to move data.
**Trade-off.** Users lose history on device change unless they export. Revisit with an explicit, opt-in backup design if requested.

## D-009 Typography: platform sans-serif with tabular figures — Accepted (M1)

No bundled or downloadable fonts (offline, APK size, no Play Services font provider). Metric styles enable `tnum` so changing digits don't jitter. Revisit if a brand typeface is supplied.

## D-010 Fixed brand colours, no Material You dynamic colour — Accepted (M1)

Outdoor contrast must be predictable; wallpaper-derived palettes could break it. Warning colour and secondary text are provided via `VeloTheme.colors` (extended tokens).

## D-011 Map provider deferred; placeholder only — Accepted (spec §11)

`MapPlaceholder` is used wherever a map will appear. `core:map-contract` (MapRenderer, MapState, GeoPoint, MapRoute, MapMarker) arrives with the first real route data (M4/M5). Recording never depends on map rendering.

## D-012 Test strategy in a device-less CI — Accepted (M1)

JVM unit tests for logic and ViewModels; Robolectric for Compose UI and Hilt-wired navigation; instrumented tests (`androidTest`) compile in CI but must be run on a real device/emulator. Shared fakes and rules use Gradle `java-test-fixtures` (`FakeUserPreferencesRepository`, `MainDispatcherRule`).

## D-013 Internal units are SI — Accepted (spec §8)

Metres, metres/second, milliseconds, `Instant` (UTC). Conversion to km/h, mph, km, mi happens only in `core:common` formatters at the presentation edge. Goals are stored in metres even when entered in miles.

## D-014 Tracking engine is pure Kotlin in `core:tracking` — Accepted (M3)

`RideTrackingEngine` depends only on repository interfaces, `LocationProvider`, `MonotonicClock` and `java.time.Clock`, never on Android. The Android foreground service (M4) will host it. This lets the whole ride lifecycle (filtering, pauses, batching, failed writes, process death) be tested on the JVM with virtual time. `MonotonicClock` and `LocationProvider` live in `domain:repository` next to the other ports; their Android implementations are in `core:location`.

## D-015 Recovery pointer is part of `RideRepository` — Accepted (M2), deviation from plan

The plan listed a separate `TrackingStateRepository`. The recovery pointer is instead written by `RideRepository.startRide/checkpoint/finishRide` in the **same transaction** as the ride and its points, so the pointer can never disagree with stored data. A separate repository could not guarantee that atomicity.

## D-016 Recovery counts the process-death gap as elapsed, never as moving — Accepted (M3)

After a crash the ride resumes in PAUSED. Elapsed = stored elapsed + the wall-clock gap since the last checkpoint, because the ride was in progress. Moving time and distance are not extrapolated (no invented data). The next fix starts a new segment.

## D-017 Start Ride stays disabled until Milestone 4 — Superseded in M4 (Start enabled for GPS only)

The plan (M3 step 5) said Ride Preparation enables Start for GPS mode. Without the foreground service and the live-ride screen there is no way to see, pause or finish a ride, and recording would stop as soon as the app is backgrounded. Start therefore stays disabled, while Ride Preparation shows real GPS readiness and the permission flow. The engine is wired into the Hilt graph (verified by `DependencyGraphTest`) but not called from the UI.

## D-018 Sensor and hybrid modes rejected by the engine until M7 — Superseded in M7 by D-024

`start(SENSORS_ONLY | HYBRID)` returns `StartResult.UnsupportedMode` rather than silently recording GPS-only. The modes stay selectable in Ride Preparation, as before, and Start is disabled anyway (D-017).

## D-019 Room database tests run under Robolectric — Accepted (M2)

DAO, repository, transaction, cascade, index and schema-validation tests (`MigrationTestHelper` against the committed v1 JSON) run as JVM tests with Robolectric's SQLite, so they run in the device-less build. The same tests can move to `androidTest` if device SQLite behaviour differs. That has not been verified on a device yet.

## D-020 `RideSessionController` port; command results live in `core:model` — Accepted (M4)

Features call use cases, which call a `RideSessionController` interface in `domain:repository`. Its Android implementation (`service:ride-tracking`) runs the engine command and starts the foreground service. The result types (`StartResult`, `TransitionResult`, `FinishResult`, `RecoveryResult`) moved from `core:tracking` to `core:model` so the port can use them without a module cycle. This is a package move only: the types and behaviour are unchanged.

## D-021 Engine stays an app singleton; the service is the foreground holder — Accepted (M4)

The service does not own the engine. It keeps the process in the foreground, mirrors the engine into the notification and stops itself when the engine is IDLE. This keeps the engine testable on the JVM (D-014) and lets the UI and the notification drive the same instance. If Android refuses the foreground start, an active ride is paused instead of recording without protection.

## D-022 Finish needs a confirmation in the app, not in the notification — Accepted (M4), deviation from the layout plan

The UI/UX plan proposed long-press Finish. A confirmation dialog is used instead: it is discoverable, works with TalkBack, and a mistaken tap costs nothing. Finish in the notification is one tap because the ride is saved, not lost, and notification actions cannot show a dialog.

## D-023 Live dashboard scope in M4 — Accepted (M4)

There is no map (no provider yet, O-1). `core:map-contract` is **not** created in M4, because the request excluded map work and there is no renderer to put behind it; it arrives with the provider decision. There is no high-contrast variant yet (planned in M8 polish). Elevation is shown in metres for both unit systems until the analytics formatters (M6). The whole live state is collected once per second; there is no per-metric state slicing yet, which can be revisited if profiling shows recomposition cost.

## D-024 Sensor and hybrid modes: one source per interval — Accepted (M7), supersedes D-018

`RideTrackingEngine` now delegates all accounting to `RideMetricsProcessor` (`domain:calculation`). GPS-only behaviour is unchanged: it delegates entirely to `GpsTrackProcessor`, and every M3/M4 engine test still passes unchanged. In hybrid mode each time interval is credited by exactly one source. GPS increments made while the sensor is live are held as pending and are discarded by the next sensor reading, or credited once the sensor goes stale (5 s). A sensor reading after the sensor was not live, after a reconnect (new connection epoch) or after pause/resume only sets a baseline. BLE and GPS speeds are never mixed. Sensors-only mode records no route and fabricates no coordinates. `StartResult.UnsupportedMode` is replaced by `NoSensor` and `BluetoothUnavailable`. See BLUETOOTH.md §7.

## D-025 Milestones 5 and 6 skipped; M7 implemented before them — Accepted (user request)

The user asked for M7 directly after M4. History & details (M5) and Analytics (M6) were **not started** at that point. M6 was delivered afterwards together with M8's export scope (D-031–D-036), and M5 last (D-037–D-039). Nothing in M7 depends on them. Stored sensor samples are now read back by Ride Details (speed and cadence charts).

## D-026 Sensor capabilities are read or observed, never guessed — Accepted (M7)

A saved sensor's type comes from the CSC Feature characteristic. If that cannot be read, Sensor management infers the type from the data received during the test connection, and saving waits until the type is known. Sensors-only mode needs a saved sensor that reports wheel revolutions; otherwise start returns `NoSensor`. Heart-rate sensors are not offered (D-030).

## D-027 Wheel circumference is fixed for the duration of a ride — Accepted (M7)

The engine reads the circumference at start (and on recovery). A change during a ride applies to the next ride. This keeps a ride's distance consistent with a single value. Re-scaling past distance retroactively would also be wrong for the part already ridden.

## D-028 Reference-counted connection manager with explicit backoff — Accepted (M7), deviation from the design

`AndroidSensorConnectionManager` is a singleton. Clients (ride tracking, a test connection) request address sets, and the manager connects the union. The earlier design used `autoConnect = true` for background reconnection. Instead, links use `autoConnect = false` and retry with exponential backoff (1 s up to 30 s, indefinitely while requested). This gives a visible state (`RECONNECTING`, attempt n, `WAITING_FOR_BLUETOOTH`) and avoids the platform's opaque autoConnect behaviour. The cost may be battery while a sensor is out of range for a long time, which is unmeasured (no device).

## D-029 Foreground service type follows the tracking mode — Accepted (M7)

GPS only → `location`; sensors only → `connectedDevice`; hybrid → `location` plus `connectedDevice` when `BLUETOOTH_CONNECT` is granted. On a sticky restart the mode is unknown until recovery, so the types are chosen from the granted permissions. The manifest declares `location|connectedDevice` and `FOREGROUND_SERVICE_CONNECTED_DEVICE`. Android refusing `startForeground` is not exercised by Robolectric (TESTING.md).

## D-030 Heart rate deferred; fixtures synthetic; opt-in capture log — Accepted (M7)

M7 asked for CSC only, so the Heart Rate profile is not implemented. The decoder fixtures were requested as *recorded*, but there was no hardware. They are generated from the specification byte layout, labelled `origin: SYNTHETIC` in every file, and the generator is committed. `CscCaptureLog` (log tag `VeloCsc`, off unless enabled with `setprop`) writes notifications in fixture format so real recordings can replace or join them (BLUETOOTH.md §9). No hardware compatibility is claimed.

## D-031 Analytics: counted rides and day attribution — Accepted (M6)

Analytics, goals, records, Home and export count **completed and interrupted** rides. Interrupted rides hold validated data up to their last checkpoint, and dropping them would under-report real riding. Rides still being recorded are excluded. A ride belongs to the local date on which it **started**, in the device's **current** time zone; a ride crossing midnight is not split. Splitting would need per-point distance, which sensor-only rides do not have. Rides are stored in UTC and regrouped whenever the zone changes, so one ride is never counted in two zones. The calendar comes from `CalendarSource` (time-zone/date/locale broadcasts plus a minute timer) rather than the injected `Clock`, whose zone is fixed when it is created.

## D-032 Analytics presentation rules — Accepted (M6), resolves O-6

- Weeks start on the locale's first day of the week.
- The Progress screen shows the last 7 days, 8 weeks or 12 months.
- There is **no monthly goal**, because preferences only define daily and weekly goals and adding one was not requested. The monthly view says so instead of deriving one.
- Average speed is always total distance ÷ total moving time.
- A period without moving time has no average speed: a gap in the chart and "–" in tiles, never 0.
- Fastest-average record eligibility: at least 5 km and 10 minutes moving.
- Streaks do not break on an unfinished current period.

## D-033 Charts are dependency-free Canvas components — Accepted (M6), resolves O-4

`SimpleBarChart` (now with a dashed goal line and a scale label) and the new `SimpleLineChart` (gaps for missing values) cover the distance and speed charts. Vico is **not** adopted. Two simple chart types do not justify a dependency, and owning them keeps full control of accessibility: each chart is one node whose description reads every value. Revisit if ride details (M5) need zoomable or multi-series charts. M5 added one more own component, `TimeSeriesChart`, rather than a library (D-039).

## D-034 Export architecture — Accepted (M8)

- **Writers**: `core:export` is a pure JVM module (GPX/CSV), so the formats are tested on the JVM against the official GPX XSD and a strict RFC 4180 parser.
- **Android side**: `core:platform` (new) holds `SafExportDocumentSink` and `AndroidCalendarSource`.
- **Planning**: `domain:usecase` plans scopes with local calendar boundaries and streams rides into the sink.
- **One file per export** via `ACTION_CREATE_DOCUMENT`. The earlier design's `OpenDocumentTree` bulk export is not implemented; "summary + track points" is two exports.
- **Several rides in GPX** are several `<trk>` elements. Rides without GPS points are skipped and the user is told how many.
- **Failure**: a failed or cancelled export deletes the partial document.

## D-035 Export format details differ from the original design — Accepted (M8)

- **Summary CSV** gains `status`, `start_time_local` (wall time with offset) and `gps_point_count`.
- **Track CSV** gains `segment`.
- **Timestamps** carry milliseconds.
- **Average speed** in the summary is recomputed as distance ÷ moving time, and left empty without moving time.
- **GPX** carries no speed or accuracy, because GPX 1.1 has no element for them and no extension schema is introduced. The track CSV carries them.
- **Coordinates** have 7 decimals.

See EXPORT.md.

## D-036 Milestone 8 delivered as export only; Home and History adjustments — Accepted (M8 request scope)

The request listed GPX, both CSVs and SAF for M8. The plan's other M8 items are **not done**:
- UI polish and high-contrast review;
- battery profiling;
- release signing via `keystore.properties`;
- targetSdk review (O-5);
- full device regression.

**Update (M8 release items):** UI polish, the high-contrast review, release signing and the targetSdk review were then done (D-040–D-043). Battery profiling and device regression are still **not done**: no device is available; they have written protocols (docs/BATTERY.md, docs/RELEASE.md §5).

Because ride details (M5) still did not exist, Home's recent rides were made not clickable and the History placeholder pointed to Progress and Export. **Superseded by M5**: recent rides open Ride Details and History is the real list.

## D-037 Route preview without a map; map provider still open — Accepted (M5), O-1 stays open

The plan put the map provider decision (O-1) in M5. It is **not** taken here: it changes dependencies, permissions (network for tiles) and privacy, and it is the user's call. Ride Details instead draws the stored route as a **shape**, to scale and north up, on a plain Canvas (`RouteShapeBuilder` in `domain:calculation`, `RouteCanvas` in `feature:ride-details`):
- local equirectangular projection in metres around the route's centre latitude; a route crossing ±180° longitude is unwrapped;
- one line per stored segment, so nothing is drawn across a pause or a GPS gap; start and end are marked, with a text legend;
- Douglas–Peucker simplification to at most 800 drawn points, keeping every segment's first and last point;
- sensors-only rides say there is no route; nothing is invented.

`core:map-contract` is still not created: it arrives with a provider. When one is chosen, the route shape can stay as the offline fallback. The History list shows no per-ride route thumbnail: it would load every ride's points to draw the list.

## D-038 History and ride details rules — Accepted (M5)

- **Which rides**: completed and interrupted (as in analytics and export, D-031); a ride still being recorded never appears.
- **Filters** are local calendar dates in the current zone, by the ride's start date: 7 days = today and the 6 days before; 30 days = today and the 29 before; All; a custom inclusive range (reversed ranges are swapped). The filter survives process death.
- The list is newest first, grouped by local month, with weighted totals for the filter (D-032 rules).
- **Delete** asks for confirmation, then removes the ride, its points and its sensor samples (database cascade). It is refused for a ride that is active, paused or still the recovery target. There is no undo; the dialog suggests exporting first.
- **Export from details** opens Export with that ride preselected (`ExportDestination(rideId)`); format choice stays on the Export screen.
- Finishing a ride offers "View ride details", which opens the ride on top of the History tab, so Back lands on the list.

## D-039 Ride charts — Accepted (M5), deviates from the plan

The plan listed Vico charts for speed, elevation, cadence and heart rate. Delivered:
- An own `TimeSeriesChart` (design system), consistent with D-033: one accessibility node with a spoken summary (time span, lowest and highest value).
- The x axis is **elapsed time since start**, split into 120 equal buckets, each the average of the samples in it. A bucket without samples is a **gap** (pauses, GPS gaps, sensor dropouts), never zero.
- **Speed**: sensor speed where a sensor reported in the bucket, otherwise GPS (the fix's speed, or the speed from the previous point of the same segment). The source is stated under the chart. Values outside 0–40 m/s are dropped.
- **Altitude**: raw GPS altitude, labelled as such; the elevation-gain tile keeps the filtered value.
- **Cadence**: sensor cadence including coasting zeros (0–250 rpm).
- **Heart rate**: not shown. No heart-rate data is recorded (D-030).
- Charts without data are left out, and a ride with none says so.
- History cards show date, start time, distance, moving time, weighted average speed, interrupted status and non-GPS tracking mode. Max speed and a route thumbnail are on Ride Details only.

## D-040 Palette corrected for contrast; high-contrast ride screen — Accepted (M8), deviates from the spec palette

A contrast audit (`ContrastTest`, WCAG 2.x formula) found text pairs below 4.5:1 in the spec palette (§5.1). Changed, keeping the hue and only darkening or lightening:

| Colour | Spec | Now | Worst pair before → after |
|---|---|---|---|
| Dark textSecondary | #8C9B91 | #919F95 | on surfaceHigh 4.43 → ≥ 4.5 |
| Light primary | #218653 | #1C7347 | on the dialog colour 3.95, on primaryContainer 3.68 → ≥ 4.5 |
| Light textSecondary | #69776E | #616D65 | 4.07–4.40 → ≥ 4.5 |
| Light warning | #B7791F | #926119 | as text 3.40 → ≥ 4.5 |

`ContrastTest` now checks every text colour on every background, surface and dialog colour, and the button and container pairs, so a future palette change that breaks AA fails the build.

**High contrast.** Two extra palettes (`VeloTheme(highContrast = true)`), pure black or pure white background, white/black text, and at least **7:1 (AAA)** for every text pair; cards get a 2 dp outline because surfaces are no longer distinguishable by tone. They are used **only on the live ride dashboard**, in the light or dark variant of the current theme, where outdoor reading matters. The rider turns it on with a toggle on the dashboard or in Settings ("High-contrast ride screen"); it is stored in DataStore (`highContrastRide`, default off). The rest of the app keeps the normal palette: applying it app-wide was not asked for and would remove the design's surface hierarchy. The spec's "primary accent only" is kept: the accent is the only colour besides warning and error.

Not verified: how it reads in sunlight on a real screen.

## D-041 Release signing from `keystore.properties` — Accepted (M8)

- Signing reads `keystore.properties` at the project root, or the file given by `-Pvelo.signing.properties`. It is never committed (`.gitignore`); `keystore.properties.example` shows the keys.
- Without the file the release build is **unsigned**, so it still builds anywhere. With a file that is incomplete or points to a missing keystore, the build **fails** with the missing keys named; it never silently signs with the debug key or skips signing.
- Verified only with a throwaway key generated for the test: the APK verifies with APK Signature Scheme v2 and the AAB with `jarsigner`. The signed APK has **not been launched**. See docs/RELEASE.md.
- R8: the existing rules were enough; the mapping shows the navigation route serializers are kept and R8 reports no missing classes.

## D-042 targetSdk stays 36 for now — Accepted (M8), O-5 reviewed, not raised

Desk review of the Android 17 (API 37) changes that apply when targeting 37 (Android Developers "Behavior changes: apps targeting Android 17"): Encrypted Client Hello and certificate transparency by default, `ACCESS_LOCAL_NETWORK`, SMS OTP delay, native library DCL protection, Contacts Provider restrictions, no writes to static final fields, a RemoteViews memory limit and a new `MessageQueue`. VELO has no network access, no SMS, no contacts, no native libraries of its own and uses a standard notification, so **none is expected to affect it**. The `MessageQueue` change and the RemoteViews limit can only be checked by running the app.

Google Play currently requires **API 36** for new apps and updates (deadline 31 August 2026). VELO already meets it. The next requirement (expected to be API 37, in about August 2027, by the yearly pattern) is **not confirmed**.

Decision: keep **targetSdk 36** until the app can be run on an Android 17 device or emulator with targetSdk 37 (instrumented tests plus the regression checklist). Raising it without running it would be a claim nobody has checked. O-5 stays open with that condition.

## D-043 Milestone 8 polish — Accepted (M8)

- **Ride notification updates only when its text changes** (`distinctUntilChanged` on the rendered content). Before, every fix, sensor update and tick reposted it (docs/BATTERY.md §2).
- **Bottom navigation** highlights the tab a detail screen was opened from: the nearest top-level destination on the back stack. Ride Details highlights History (or Home when opened from Home); Settings, Sensors and Export highlight Profile (or Ride when Sensors is opened from Ride preparation). Before, no tab was highlighted on detail screens.
- **Elevation in feet** for imperial users (live dashboard, Ride Details tile and altitude chart, Progress summary and records). This was planned in M4 ("metres for both unit systems until the analytics formatters") and had not been done. Exports keep metres (GPX requires metres; the CSV columns are named with `_m`).
- Settings: the disabled "GPS" row is now "Location settings", which opens the system location screen.
- All remaining Kotlin compiler warnings fixed (a deprecated icon, missing opt-ins, unnecessary `!!` in tests).
- The tab rule uses only public Navigation API (`getBackStackEntry`); `currentBackStack` is restricted and fails lint.

---

## Open decisions (need review)

| ID | Question | Recommendation |
|---|---|---|
| O-1 | **Map provider** (Google Maps SDK vs MapLibre + offline tiles). | **Still open after M5**: Ride Details draws a provider-independent route shape (D-037). MapLibre fits offline-first and avoids a Google API key; Google Maps gives better default tiles but needs network and Play Services. Either needs the `INTERNET` permission, which D-008 rules out, unless tiles are bundled or D-008 is revisited. |
| O-2 | **Devices without Google Play Services.** Spec fixes `FusedLocationProviderClient`, which needs GMS. | Still open: M3 ships Fused only. A platform `LocationManager` fallback can be added behind the same `LocationProvider` interface without touching the engine. Needs approval since it extends a fixed decision. On a GMS-less device, `start()` currently fails with `LocationUnavailable`. |
| O-3 | **Application ID.** Using `com.velo.cycling` (debug: `.debug` suffix). | Confirm before first store upload — it cannot change afterwards. |
| O-4 | ~~Chart library~~ | Resolved by D-033 (own Canvas charts; Vico not adopted for now). |
| O-5 | **targetSdk 37.** | Desk review done in M8 (D-042): no change expected to affect VELO. Kept at 36 (meets the current Play requirement). Raise once the app has been run on Android 17 with targetSdk 37. |
| O-6 | ~~Week start day~~ | Resolved by D-032 (locale's first day of week). |

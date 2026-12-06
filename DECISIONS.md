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

The user asked for M7 directly after M4. History & details (M5) and Analytics (M6) are **not started**. Nothing in M7 depends on them. Sensor samples are stored, but no screen reads them back yet; that belongs to ride details (M5).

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

---

## Open decisions (need review)

| ID | Question | Recommendation |
|---|---|---|
| O-1 | **Map provider** (Google Maps SDK vs MapLibre + offline tiles). | Defer until M5. MapLibre fits offline-first and avoids a Google API key; Google Maps gives better default tiles but needs network and Play Services. |
| O-2 | **Devices without Google Play Services.** Spec fixes `FusedLocationProviderClient`, which needs GMS. | Still open: M3 ships Fused only. A platform `LocationManager` fallback can be added behind the same `LocationProvider` interface without touching the engine. Needs approval since it extends a fixed decision. On a GMS-less device, `start()` currently fails with `LocationUnavailable`. |
| O-3 | **Application ID.** Using `com.velo.cycling` (debug: `.debug` suffix). | Confirm before first store upload — it cannot change afterwards. |
| O-4 | **Chart library.** Spec suggests Vico (3.x available). | Adopt Vico in M5 unless its Compose M3 module conflicts with the BOM. |
| O-5 | **targetSdk 37.** | Raise during M8 after reviewing Android 17 behaviour changes on a real device. |
| O-6 | **Week start day** for weekly analytics. | Use the device locale's first day of week (`WeekFields.of(locale)`); document in M6. |

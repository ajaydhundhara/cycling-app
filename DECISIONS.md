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

---

## Open decisions (need review)

| ID | Question | Recommendation |
|---|---|---|
| O-1 | **Map provider** (Google Maps SDK vs MapLibre + offline tiles). | Defer until M5. MapLibre fits offline-first and avoids a Google API key; Google Maps gives better default tiles but needs network and Play Services. |
| O-2 | **Devices without Google Play Services.** Spec fixes `FusedLocationProviderClient`, which needs GMS. | Keep Fused as primary; add a platform `LocationManager` fallback behind the same `LocationProvider` interface in M3. Needs approval since it extends a fixed decision. |
| O-3 | **Application ID.** Using `com.velo.cycling` (debug: `.debug` suffix). | Confirm before first store upload — it cannot change afterwards. |
| O-4 | **Chart library.** Spec suggests Vico (3.x available). | Adopt Vico in M5 unless its Compose M3 module conflicts with the BOM. |
| O-5 | **targetSdk 37.** | Raise during M8 after reviewing Android 17 behaviour changes on a real device. |
| O-6 | **Week start day** for weekly analytics. | Use the device locale's first day of week (`WeekFields.of(locale)`); document in M6. |

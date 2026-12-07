# Architecture

## 1. Overview

Single-activity Compose app, MVVM + Clean Architecture, Gradle multi-module, Hilt DI, Coroutines/Flow. Offline-first: Room (rides) and DataStore (preferences) are the sources of truth.

```
 UI (Compose screens)      feature:*        ── observes StateFlow<UiState>
        │ events                │
 ViewModels (Hilt)         feature:*        ── calls use cases only
        │
 Use cases                 domain:usecase   ── pure Kotlin
        │
 Repository interfaces     domain:repository── pure Kotlin
        ▲ implements
 Data sources              core:datastore, core:database, core:location, core:bluetooth (M7)
        ▲
 Tracking engine           core:tracking (pure Kotlin) — state machine, GPS pipeline via domain:calculation
        ▲ hosted by
 Tracking service          service:ride-tracking — foreground service + RideSessionController (what use cases call)
```

## 2. Modules

### Present (Milestones 1–4, 6, 7 and 8 export)

| Module | Type | Purpose | Depends on |
|---|---|---|---|
| `app` | Android app | Application, `MainActivity`, nav graph, app-wide DI (dispatchers, scope, wall clock, `TrackingEngineConfig`, AppInfo) | everything |
| `core:model` | JVM | Domain models/enums (`UserPreferences`, `TrackingMode`, `RideStatus`, …) | — |
| `core:common` | JVM | `UnitConversions`, `MetricFormatter`, dispatcher/scope qualifiers | model |
| `core:design-system` | Android/Compose | Theme + tokens + components | — |
| `core:datastore` | Android | `DataStoreUserPreferencesRepository` + Hilt module | common, domain:repository |
| `core:database` | Android | Room `VeloDatabase` v1, DAOs, Room repositories + Hilt modules | common, domain:repository |
| `core:location` | Android | `FusedLocationProvider`, `AndroidLocationAvailability`, `AndroidMonotonicClock` + Hilt bindings | common, domain:repository, play-services-location |
| `core:permissions` | Android/Compose | Location, notification and Bluetooth permission requests + classification, settings / enable-Bluetooth intents (UI helper, no DI) | — |
| `core:export` | JVM | GPX 1.1 and RFC 4180 CSV writers (`GpxWriter`, `CsvWriter`, `RideSummaryCsv`, `TrackPointCsv`); test fixtures with the official GPX XSD validator | model |
| `core:platform` | Android | `SafExportDocumentSink` (Storage Access Framework) and `AndroidCalendarSource` (zone/date/locale) + Hilt bindings | common, domain:repository |
| `core:bluetooth` | Android | BLE availability, CSC scanner, reference-counted `AndroidSensorConnectionManager`, `GattSensorLink` + GATT queue + reconnect backoff, capture log, Hilt bindings | common, domain:repository, domain:calculation |
| `service:ride-tracking` | Android | `RideTrackingService` (location / connectedDevice foreground service, notification + actions), `ServiceRideSessionController` + Hilt binding | common, core:tracking, domain:repository |
| `core:tracking` | JVM | `RideTrackingEngine` state machine, batching, recovery, sensor connections and samples | model, domain:repository, domain:calculation, common |
| `domain:calculation` | JVM | Haversine, GPS filtering (`GpsTrackProcessor`), speed, movement, max speed, elevation; CSC decoder and revolution processors; `RideMetricsProcessor` (GPS / sensor / hybrid accounting); route shape for drawing (`RouteShapeBuilder`) and ride chart series (`RideChartsBuilder`) | model |
| `domain:analytics` | JVM | Local-calendar periods, weighted totals, progress report, goals, personal records | model |
| `domain:repository` | JVM | Repository interfaces, `LocationProvider`, `MonotonicClock`, `RideSessionController`, `CalendarSource`, `ExportDocumentSink`, sensor ports (`SensorScanner`, `SensorConnectionManager`, `BluetoothAvailabilityProvider`) | model |
| `domain:usecase` | JVM | Use cases (incl. progress, home summary, ride history, ride details, delete, export planning and writing) | domain:repository, domain:calculation, domain:analytics, core:export, common |
| `feature:home` | Android/Compose | Home dashboard | design-system, usecase |
| `feature:ride-setup` | Android/Compose | Ride preparation (GPS readiness, permission flow, wheel circumference) | 〃 + core:permissions |
| `feature:live-ride` | Android/Compose | Live dashboard, finish confirmation, ride summary | 〃 |
| `feature:ride-history` | Android/Compose | History list with 7 days / 30 days / All / date-range filters, grouped by month | 〃 |
| `feature:ride-details` | Android/Compose | Ride details: metrics, route shape (no map), speed / altitude / cadence charts, export, delete | 〃 |
| `feature:progress` | Android/Compose | Daily/weekly/monthly analytics, goals, distance and speed charts, records | 〃 |
| `feature:export` | Android/Compose | Export format/scope selection, plan preview, SAF create-document flow | 〃 |
| `feature:settings` | Android/Compose | Profile + Settings | 〃 |
| `feature:sensor-management` | Android/Compose | Scan, test connection, save/forget sensors, wheel circumference | 〃 + core:permissions |

### Planned

`core:map-contract` arrives with the map provider decision (DECISIONS O-1, still open; D-037).

`domain:calculation` and `core:tracking` are pure Kotlin, so the whole GPS pipeline and ride lifecycle are unit-tested on the JVM with fakes and virtual time (D-014). The CSC decoding and hybrid accounting live there too (M7), so only GATT plumbing needs Android.

## 3. Rules

1. UI never touches GPS/BLE/Room directly; features depend on `domain:usecase` only (enforced by `velo.android.feature` convention plugin dependencies).
2. Domain modules are `velo.jvm.library` — Android classes cannot be imported.
3. Room is the source of truth for saved rides; the tracking engine writes through repositories.
4. The tracking foreground service owns the active ride; UI observes its `StateFlow`.
5. Immutable UI state classes; one `uiState: StateFlow` per ViewModel; events as plain functions.
6. No circular module dependencies (Gradle enforces).
7. Time comes from an injected `java.time.Clock` (wall clock, timestamps only) and an injected `MonotonicClock` (all durations and speeds).
8. Feature modules may use `core:permissions` (a UI helper), never data modules; the permission *state* reaches ViewModels through `ObserveLocationAvailabilityUseCase`.

## 4. Build logic

`build-logic/convention` provides:

| Plugin id | Applies |
|---|---|
| `velo.android.application` | AGP app, Compose compiler, SDK levels, Java 17 |
| `velo.android.library` | AGP library, SDK levels, standard test deps |
| `velo.android.library.compose` | library + Compose |
| `velo.android.feature` | library.compose + Hilt + serialization + standard feature deps and test fixtures |
| `velo.hilt` | KSP + Hilt |
| `velo.jvm.library` | Kotlin JVM, Java 17, test deps |

Versions live only in `gradle/libs.versions.toml`.

## 5. Navigation

Type-safe Navigation Compose. Each feature exposes a `@Serializable` destination object, a `NavGraphBuilder` extension and a `NavController.navigateTo…` helper. `:app` assembles `VeloNavHost`. Bottom-tab navigation pops to the start destination with `saveState/restoreState` so each tab keeps its scroll state. From M4, an "active ride" bar above the bottom navigation links back to the live dashboard whenever a ride is running.

## 6. Threading

- `Dispatchers.Main` — UI and ViewModel state.
- `@Dispatcher(IO)` — DataStore, Room, file export.
- `@Dispatcher(Default)` — tracking and analytics computations.
- `@ApplicationScope` — app-lifetime work (DataStore scope; later, session finalisation that must outlive a screen).

## 7. Error handling

DataStore read failures fall back to defaults; corrupt files are replaced. Room/IO failures are surfaced as UI error states, never swallowed silently. The tracking engine records gaps rather than inventing data, returns typed results for every transition, keeps unwritten points buffered after a failed write, and counts failures in `persistenceFailures`.

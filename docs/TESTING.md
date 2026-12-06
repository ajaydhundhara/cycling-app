# Testing

## 1. Layers

| Layer | Tooling | Where |
|---|---|---|
| Pure logic (calculations, formatting, validation) | JUnit 4 | `src/test` of JVM modules |
| ViewModels | JUnit + kotlinx-coroutines-test + `MainDispatcherRule` + fakes | `src/test` of feature modules |
| DataStore | Real DataStore on a `TemporaryFolder` | `core:datastore` |
| Compose UI, Hilt navigation | Robolectric 4.18 + Compose UI test + Hilt testing | `src/test` (JVM-hosted) |
| Room, migrations, service | AndroidX Test on device/emulator | `src/androidTest` (M2+) |
| Real-world tracking | Manual protocol below | Physical devices |

Compose tests use the `junit4.v2` rule (StandardTestDispatcher): wait for asynchronous work (`waitUntil`) instead of relying on eager execution. ViewModel tests keep a collector on `WhileSubscribed` flows via `backgroundScope`, as the UI does.

Shared test code uses Gradle test fixtures: `testFixtures(projects.core.common)` (`MainDispatcherRule`), `testFixtures(projects.domain.repository)` (`FakeUserPreferencesRepository`).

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

## 4. Planned (per spec §14)

Unit: Haversine, speed, moving time, GPS filtering, jumps, CSC/HR decoding, wheel/cadence maths, counter rollover, daily/weekly/monthly analytics (incl. DST and week-start), CSV formatting, GPX validity.
Integration: Room persistence and migrations, repositories, ride lifecycle, service ↔ UI, sensor disconnect/recovery, session restoration.

## 5. Real-device protocol (from M4)

For each: start a ride, perform the condition for ≥ 5 min, finish, compare distance/time against a reference device, inspect the route and logs.

Screen locked · app backgrounded · GPS disabled mid-ride · poor reception (urban canyon / tunnel) · battery saver on · Bluetooth disabled mid-ride · sensor out of range and back · airplane mode / no internet · process killed (`adb shell am kill`) · device restart during ride · Android 8, 12, 14, latest; at least one aggressive-OEM device (Samsung/Xiaomi).

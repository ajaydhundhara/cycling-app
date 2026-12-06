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

Shared test code uses Gradle test fixtures: `testFixtures(projects.core.common)` (`MainDispatcherRule`), `testFixtures(projects.domain.repository)` (`FakeUserPreferencesRepository`).

## 2. Commands

```bash
./gradlew test                         # all JVM + Robolectric tests
./gradlew :feature:settings:testDebugUnitTest
./gradlew connectedDebugAndroidTest    # needs device/emulator
```

## 3. Milestone 1 coverage

**Execution status (2026-12-06):** the first five tests below ran and pass (19 tests). The rest compile but have **not been run yet**: every module that uses Robolectric needs `org.robolectric:nativeruntime-dist-compat:1.0.20`, and Maven Central kept answering HTTP 429 for that file in the build container. Run `./gradlew test` on a normal network to execute them.

| Test | Covers |
|---|---|
| `DayPeriodTest` | Greeting boundaries |
| `UnitConversionsTest` | m/s↔km/h/mph, km/mi round trip, exact mile |
| `MetricFormatterTest` | distance/speed/duration/goal formatting, negative clamping |
| `SetDistanceGoalUseCaseTest` | goal parsing (comma decimals), unit conversion, bounds, no persist on invalid |
| `DataStoreUserPreferencesRepositoryTest` | defaults, round-trip, unknown enum fallback, invalid goal rejection |
| `ComponentsTest` (Robolectric) | MetricTile semantics, GoalProgress >100%, switch row toggling |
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

# Task Status

Last updated: 2026-12-06 · Current milestone: **1 — Foundation (complete, verified, awaiting review)**

| Milestone | Status |
|---|---|
| 1. Foundation | ✅ Complete — awaiting review |
| 2. Database | ⏳ Not started (DataStore portion done in M1, see D-006) |
| 3. GPS Engine | ⏳ Not started |
| 4. Live Tracking | ⏳ Not started |
| 5. Ride History & Details | ⏳ Not started |
| 6. Analytics | ⏳ Not started |
| 7. Bluetooth | ⏳ Not started |
| 8. Export & Release | ⏳ Not started |

## Milestone 1 checklist

- [x] Repository assessment (empty repository, new project)
- [x] Gradle wrapper, version catalog, convention plugins
- [x] Module structure (see DECISIONS.md D-003)
- [x] Design system: colours, typography, spacing, shapes, elevation, components
- [x] Navigation: 5 top-level tabs + Settings, type-safe routes, per-tab state restore
- [x] Home dashboard UI: greeting, date, today metrics, daily goal progress, weekly bar chart, recent rides, latest-route placeholder, Start cycling — empty states in production, sample data only in previews/tests
- [x] Ride Preparation skeleton (tracking-mode selection persisted; start disabled)
- [x] History / Progress skeletons
- [x] Profile + Settings: theme, units, goals (validated), keep screen awake, privacy, version
- [x] DataStore preferences (pulled forward from M2)
- [x] Tests: **49 passing, 0 failing** across all 11 modules (JVM unit, ViewModel, Robolectric Compose UI, Hilt navigation)
- [x] Build verification: `assembleDebug`, `assembleRelease` (R8), `test`, `:app:assembleDebugAndroidTest`, `lintDebug` (0 errors)
- [x] Documentation set
- [ ] On-device verification (no device/emulator available in the build environment)

## Known gaps / carried forward

- Instrumented test `AppLaunchTest` compiles but has not been run on a device.
- Settings rows for GPS, sensors, wheel circumference, export are visible but disabled ("Coming in a later update").
- Settings screen doesn't highlight the Profile tab in the bottom bar.
- No release signing configuration (M8).
- Lint runs clean of errors; 6 accepted warnings in `app` (Kotlin 2.5 available — D-001; targetSdk 36 — D-002; `mipmap-anydpi-v26` kept because AAPT does not resolve the adaptive icon without it; `enableOnBackInvokedCallback` ignored below API 33).
- Home "select a metric opens details" is wired only for the goal card (→ Settings); metric drill-downs need Progress analytics (M6). Ride selection routes to History until Ride Details exists (M5).
- Recent-ride route preview shows the map placeholder (map provider decision O-1).
- No CI pipeline configured yet.

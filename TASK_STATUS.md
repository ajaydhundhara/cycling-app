# Task Status

Last updated: 2026-12-06 · Current milestone: **1 — Foundation (complete, awaiting review)**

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
- [x] Home dashboard skeleton with honest empty states (no fabricated metrics)
- [x] Ride Preparation skeleton (tracking-mode selection persisted; start disabled)
- [x] History / Progress skeletons
- [x] Profile + Settings: theme, units, goals (validated), keep screen awake, privacy, version
- [x] DataStore preferences (pulled forward from M2)
- [x] Unit tests written and passing: 19/19 in `core:model`, `core:common`, `domain:usecase`, `core:datastore`
- [ ] **Robolectric/ViewModel tests not yet executed** (`core:design-system`, all `feature:*`, `app`): they compile, but Maven Central kept returning HTTP 429 for `org.robolectric:nativeruntime-dist-compat:1.0.20`, so their runtime classpath couldn't be resolved in the build container
- [x] Documentation set
- [ ] On-device verification (no device/emulator available in the build environment)

## Known gaps / carried forward

- Instrumented test `AppLaunchTest` compiles but has not been run on a device.
- Settings rows for GPS, sensors, wheel circumference, export are visible but disabled ("Coming in a later update").
- Settings screen doesn't highlight the Profile tab in the bottom bar.
- No release signing configuration (M8).
- Lint not yet enforced in the build (to be added to CI in M2).

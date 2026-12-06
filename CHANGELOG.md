# Changelog

All notable changes to VELO are documented here. Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Changed — Milestone 1 completion pass
- Home dashboard: full UI for today's metrics, daily goal progress, weekly distance bar chart (`SimpleBarChart` in the design system), recent ride cards and latest-route placeholder; sample data in previews only.
- Home exposes `onOpenRide(id)` navigation callback (routes to History until Ride Details exists).
- Theme resolution extracted to `resolveDarkTheme()` and unit tested.
- Tests: added Home, Progress, History, theme palette tests; migrated Compose tests to the `junit4.v2` rule; fixed ViewModel/navigation tests that relied on eager dispatch. All 49 tests pass.
- Removed unused resources flagged by Lint.

### Added — Milestone 1: Foundation
- Gradle multi-module project (Gradle 9.9.3, AGP 9.5.3, Kotlin 2.4.21) with convention plugins in `build-logic/`.
- Modules: `app`, `core:model`, `core:common`, `core:design-system`, `core:datastore`, `domain:repository`, `domain:usecase`, `feature:home`, `feature:ride-setup`, `feature:ride-history`, `feature:progress`, `feature:settings`.
- VELO design system: dark/light colour schemes from the product palette, typography with tabular-figure metric styles, spacing/shape/elevation tokens, and components (`VeloCard`, `MetricTile`, `MetricValue`, `GoalProgress`, `StatusPill`, `EmptyState`, `SectionHeader`, `VeloPrimaryButton`, `MapPlaceholder`, `SettingsRow`, `SettingsSwitchRow`).
- Five-tab navigation (Home, Ride, History, Progress, Profile) plus Settings, using type-safe Navigation Compose routes.
- Home dashboard skeleton: greeting, local date, daily goal, empty states for ride-derived sections, Start cycling.
- Ride Preparation skeleton: persisted tracking-mode selection, status placeholders, map placeholder; ride start disabled.
- Profile and Settings: theme (System/Light/Dark), units (km/mi), daily and weekly goals with validation, keep-screen-awake, privacy and version info.
- DataStore-backed user preferences (pulled forward from Milestone 2; see DECISIONS.md D-006).
- Splash screen that holds until preferences load (no theme flash), adaptive launcher icon.
- Unit tests (JVM), Robolectric Compose UI and Hilt navigation tests, one instrumented smoke test.

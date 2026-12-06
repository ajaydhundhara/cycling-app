# UI / UX

## 1. Direction

Modern, minimal, outdoor-inspired premium fitness. Large numerals, rounded cards, clear hierarchy, restrained motion, excellent contrast for outdoor reading.

## 2. Design tokens (`core:design-system`)

### Colour
| Token | Dark | Light |
|---|---|---|
| background | #101A16 | #F5F8F5 |
| surface | #1C2922 | #FFFFFF |
| surfaceHigh (tracks, pills) | #26352D | #EAF0EB |
| primary | #A5E9B3 | #218653 |
| onPrimary | #0B3A1E | #FFFFFF |
| textPrimary | #FFFFFF | #17241C |
| textSecondary | #8C9B91 | #69776E |
| warning | #E6B85C | #B7791F |
| outline | #34463B | #D5DED8 |

Accessed via `MaterialTheme.colorScheme` or `VeloTheme.colors` (extended: textPrimary/Secondary, warning, positive, surfaceHigh). Dynamic colour is disabled (DECISIONS D-010). Theme preference: System / Light / Dark, persisted.

### Typography
Material 3 type scale on platform sans-serif, plus `VeloTheme.metricTypography`:
`hero` 112 sp bold (live current speed only), `large` 48 sp, `medium` 28 sp, `small` 20 sp, `unit` 14 sp, `label` 12 sp caps. All metric styles use tabular figures.

### Spacing / shape / elevation
Spacing 2/4/8/12/16/24/32/48 dp; screen horizontal padding 20 dp; large touch target 64 dp (gloves). Shapes 6/10/16/24/32 dp; cards use `large` (24 dp). Cards are flat (0 dp); elevation reserved for floating UI.

## 3. Components

`VeloCard`, `MetricValue`, `MetricTile`, `SimpleBarChart`, `GoalProgress`, `StatusPill`, `EmptyState`, `SectionHeader`, `VeloPrimaryButton`, `MapPlaceholder`, `SettingsRow`, `SettingsSwitchRow`. Status is conveyed with text + colour, never colour alone. Metric tiles merge semantics into one spoken phrase ("Distance: 12.40 km").

## 4. Screens

| Screen | M1 state |
|---|---|
| Home | Greeting by local time, full local date; Today metrics (distance, avg speed, moving time, rides); Daily goal progress (tap → Settings); This week bar chart; Recent rides with latest-route placeholder; Start cycling → Ride tab. Each section has an empty state; production shows empty states until ride data exists (M2) |
| Ride Preparation | Map placeholder, tracking-mode radio cards (persisted), real GPS status pill (hidden for Sensors only) (Checking / Permission needed / Precise location needed / Location is off / Ready) with an explanation and one fix action (Allow location · Open app settings · Turn on location), re-checked on resume; Bluetooth pill for sensor modes (Not supported / No sensor saved / No speed sensor / Permission needed / Bluetooth is off / Ready) with one action (Set up sensors · Allow Bluetooth · Open app settings · Turn on Bluetooth) — in Hybrid a Bluetooth problem is a warning, GPS is used; wheel circumference row opens Sensor management; Start enabled when the mode's requirements are met, otherwise disabled with the reason; asks for notification permission (Android 13+, optional) then opens the live dashboard; "Open current ride" while one is recorded |
| Live Ride | Status pills in a wrapping row (Recording / Stopped / Paused; GPS good / searching / weak / lost / off, hidden for Sensors only; sensor: receiving / connecting / reconnecting / no data / Bluetooth unavailable), "Speed from sensor/GPS" in Hybrid, missing-sensor notice in Sensors only, cadence tile (Sensors only replaces elevation; Hybrid adds it; "–" without data), "Ride restored" notice after recovery, GPS-lost and command-problem notices, current speed in `hero`, grid: distance, moving time, elapsed time, avg speed, max speed, elevation gain, map placeholder, large Pause/Resume, Finish with confirmation; summary "Ride saved" read back from Room after finishing; keep-screen-awake honoured; no bottom navigation |
| App shell | Active-ride bar above the bottom navigation on every other screen (status, distance, elapsed, Open) |
| History | Empty state |
| Progress | Daily/Weekly/Monthly segmented control, empty state |
| Profile | Privacy statement, goals summary, links: Settings, Bicycle and Sensors (→ Sensor management), Export (disabled, "Coming in a later update") |
| Settings | Theme, units, daily/weekly goal dialogs with validation, keep screen awake, Sensors and Wheel (→ Sensor management), GPS/export (disabled), privacy text, version |
| Sensor management (M7) | Bluetooth card (state + one fix action), wheel circumference card + dialog (presets, manual mm, 1000–3000), saved sensors (type, connection state; Test, Forget with confirmation), test-connection card (live speed / cadence / notification count, capabilities from the sensor; Save once known), scan (20 s, CSC sensors only, sorted by signal), note that compatibility with specific models is unverified |

### Live Ride layout (implemented M4; differences in DECISIONS D-022, D-023)
Top: GPS + sensor status pills and elapsed time. Centre: current speed in `hero`, unit below. Grid: distance, moving time, average, max. Bottom: large Pause (→ Resume) and long-press Finish to avoid accidental stops. High-contrast variant: pure black/white background, primary accent only. Each metric is its own composable reading a narrow `State` slice so a location update recomposes only changed values.

## 5. Empty, loading, error states

- Loading: centred progress indicator (Home), splash held until preferences load (no theme flash).
- Empty: icon + title + one-sentence explanation of what will appear and when.
- Errors: inline message with recovery action (M2+). Never show zeros or sample numbers as if they were real data.

## 6. Accessibility

Content descriptions for icon-only buttons; headings marked with `semantics { heading() }`; 48 dp+ targets (64 dp for primary ride controls); text scales with system font size; RTL supported.

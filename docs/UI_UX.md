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
| primary | #A5E9B3 | #1C7347 |
| onPrimary | #0B3A1E | #FFFFFF |
| textPrimary | #FFFFFF | #17241C |
| textSecondary | #919F95 | #616D65 |
| warning | #E6B85C | #926119 |
| outline | #34463B | #D5DED8 |

Four values differ from the original spec palette so every text pair reaches WCAG AA (4.5:1); `ContrastTest` enforces it (DECISIONS D-040).

**High contrast (ride screen only, M8):** background #000000 / #FFFFFF, text #FFFFFF / #000000, secondary text #E6E6E6 / #1F1F1F, raised surface #1F1F1F / #EDEDED, light primary #0F5A35, light warning #6B4500, light error #8C0009; cards outlined 2 dp. Every text pair ≥ 7:1 (AAA).

Accessed via `MaterialTheme.colorScheme` or `VeloTheme.colors` (extended: textPrimary/Secondary, warning, positive, surfaceHigh). Dynamic colour is disabled (DECISIONS D-010). Theme preference: System / Light / Dark, persisted.

### Typography
Material 3 type scale on platform sans-serif, plus `VeloTheme.metricTypography`:
`hero` 112 sp bold (live current speed only), `large` 48 sp, `medium` 28 sp, `small` 20 sp, `unit` 14 sp, `label` 12 sp caps. All metric styles use tabular figures.

### Spacing / shape / elevation
Spacing 2/4/8/12/16/24/32/48 dp; screen horizontal padding 20 dp; large touch target 64 dp (gloves). Shapes 6/10/16/24/32 dp; cards use `large` (24 dp). Cards are flat (0 dp); elevation reserved for floating UI.

## 3. Components

`VeloCard`, `MetricValue`, `MetricTile`, `SimpleBarChart` (optional dashed goal line, scale label), `SimpleLineChart` (gaps for missing values), `TimeSeriesChart` (many values over time, gaps for missing data, axis labels; M5), `DateRangePickerDialog` (shared by History and Export), `GoalProgress`, `StatusPill`, `EmptyState`, `SectionHeader`, `VeloPrimaryButton`, `MapPlaceholder`, `SettingsRow`, `SettingsSwitchRow`. Status is conveyed with text + colour, never colour alone. Metric tiles merge semantics into one spoken phrase ("Distance: 12.40 km"). Charts are one node whose description reads every value ("Distance per period: Mon 41.0 km; Tue no rides; …"). A missing value is shown as "–", never 0.

## 4. Screens

| Screen | M1 state |
|---|---|
| Home | Greeting by local time, full local date; Today metrics (distance, avg speed, moving time, rides); Daily goal progress (tap → Settings); This week bar chart; Recent rides (latest 3, each opens Ride Details) with latest-route placeholder; Start cycling → Ride tab. All from saved rides in the current local calendar (M6). Each section has an empty state when there is no data |
| Ride Preparation | Map placeholder, tracking-mode radio cards (persisted), real GPS status pill (hidden for Sensors only) (Checking / Permission needed / Precise location needed / Location is off / Ready) with an explanation and one fix action (Allow location · Open app settings · Turn on location), re-checked on resume; Bluetooth pill for sensor modes (Not supported / No sensor saved / No speed sensor / Permission needed / Bluetooth is off / Ready) with one action (Set up sensors · Allow Bluetooth · Open app settings · Turn on Bluetooth) — in Hybrid a Bluetooth problem is a warning, GPS is used; wheel circumference row opens Sensor management; Start enabled when the mode's requirements are met, otherwise disabled with the reason; asks for notification permission (Android 13+, optional) then opens the live dashboard; "Open current ride" while one is recorded |
| Live Ride | Status pills in a wrapping row (Recording / Stopped / Paused; GPS good / searching / weak / lost / off, hidden for Sensors only; sensor: receiving / connecting / reconnecting / no data / Bluetooth unavailable), "Speed from sensor/GPS" in Hybrid, missing-sensor notice in Sensors only, cadence tile (Sensors only replaces elevation; Hybrid adds it; "–" without data), "Ride restored" notice after recovery, GPS-lost and command-problem notices, current speed in `hero`, grid: distance, moving time, elapsed time, avg speed, max speed, elevation gain, map placeholder, large Pause/Resume, Finish with confirmation; summary "Ride saved" read back from Room after finishing, with Done (→ Home) and View ride details (→ Ride Details on top of History); keep-screen-awake honoured; high-contrast toggle (64 dp) next to the status pills, saved as a preference (M8); no bottom navigation |
| App shell | Active-ride bar above the bottom navigation on every other screen (status, distance, elapsed, Open). On a detail screen the tab it was opened from stays highlighted (M8) |
| History (M5) | Filter chips: 7 days (default), 30 days, All, Dates (date-range picker; the chip then shows the range); filter saved across process death. Summary card: ride count, distance, moving time, weighted avg speed. Rides newest first under local month headings; each card: weekday, date and start time, Interrupted pill, tracking mode if not GPS, distance, moving time, avg speed ("–" without moving time); one spoken phrase per card; tap → Ride Details. Empty states: "No rides yet" and "No rides in this period" |
| Ride Details (M5) | Top bar: Back, Export this ride (→ Export with the ride preselected), Delete (confirmation dialog; hidden while recording). Full local date and start–end time; Interrupted pill and explanation. Metrics: distance, moving time, avg speed (weighted), max speed, elapsed time, elevation gain. Route card: the route shape to scale, north up, start/end dots with a text legend, a note that there is no map and how stretches are split; or "No route: recorded with sensors only" / "No GPS route was recorded". Charts over elapsed time with gaps: speed (source stated), altitude (raw GPS, labelled), cadence (with coasting); each left out without data. "Recorded with": tracking mode, GPS point and sensor sample counts. Snackbar if deleting is refused or fails; Not-found state for a deleted ride |
| Progress (M6) | Daily/Weekly/Monthly selector (saved across process death); summary of the current period (distance, rides, moving time, weighted avg speed, elevation gain, avg per ride, previous period, note on how the average is computed); goals (today and this week with progress, streaks, buckets meeting goal; monthly view explains there is no monthly goal); distance bar chart with goal line; average-speed line chart with gaps; personal records with dates; all-time total. Empty state without rides |
| Profile | Privacy statement, goals summary, links: Settings, Bicycle and Sensors (→ Sensor management), Export (→ Export) |
| Settings | Theme, units, daily/weekly goal dialogs with validation, keep screen awake, high-contrast ride screen, Sensors and Wheel (→ Sensor management), Export (→ Export), Location settings (→ system screen), privacy text, version |
| Export (M8) | Intro (no storage permission), format (GPX route / ride summary CSV / track points CSV, each explained), rides (all / date range with a date-range picker / one ride from a list showing interrupted and no-route notes), plan card (ride and point count, rides left out, file name, or the reason it cannot export), Export → system "create document" picker; snackbar on success or failure |
| Sensor management (M7) | Bluetooth card (state + one fix action), wheel circumference card + dialog (presets, manual mm, 1000–3000), saved sensors (type, connection state; Test, Forget with confirmation), test-connection card (live speed / cadence / notification count, capabilities from the sensor; Save once known), scan (20 s, CSC sensors only, sorted by signal), note that compatibility with specific models is unverified |

### Live Ride layout (implemented M4; differences in DECISIONS D-022, D-023)
Top: GPS + sensor status pills and elapsed time. Centre: current speed in `hero`, unit below. Grid: distance, moving time, average, max. Bottom: large Pause (→ Resume) and long-press Finish to avoid accidental stops. High-contrast variant (M8, D-040): pure black or white background in the current light/dark mode, primary accent only, outlined cards; toggled on the dashboard or in Settings. Each metric is its own composable reading a narrow `State` slice so a location update recomposes only changed values.

## 5. Empty, loading, error states

- Loading: centred progress indicator (Home), splash held until preferences load (no theme flash).
- Empty: icon + title + one-sentence explanation of what will appear and when.
- Errors: inline message with recovery action (M2+). Never show zeros or sample numbers as if they were real data.

## 6. Accessibility

Content descriptions for icon-only buttons; headings marked with `semantics { heading() }`; 48 dp+ targets (64 dp for primary ride controls); text scales with system font size; RTL supported. Elevation is shown in feet for imperial users (M8).

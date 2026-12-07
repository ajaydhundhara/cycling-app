# Analytics, goals and records

Status: **Implemented in Milestone 6.** The calculations are pure Kotlin in `domain:analytics`, unit-tested on the JVM.

## 1. Which rides count

Completed and **interrupted** rides count (`CountedRides`). An interrupted ride holds real, validated distance and time up to its last checkpoint. A ride still being recorded (active or paused) is not counted until it is finished. Stored values that are negative or not finite count as 0 (DECISIONS D-031).

## 2. Local calendar

- Rides are stored in UTC. All grouping is done at display time in the device's **current** time zone (`CalendarSource`). After a time-zone change the same rides regroup into the new zone: one ride is never split between two zones.
- A ride belongs entirely to the local date on which it **started**, even if it crosses midnight (D-031).
- Periods are defined on `LocalDate`s:
  - A day is one calendar day, whether it lasts 23, 24 or 25 hours (DST).
  - A week starts on the locale's first day of the week (`WeekFields.of(locale)`, resolving O-6).
  - A month is a calendar month.
- When a date range must become instants (export), the bounds are `atStartOfDay(zone)`. That handles a day starting inside a DST gap.
- `AndroidCalendarSource` emits on time-zone, time, date and locale broadcasts and at every minute boundary, so "today" rolls over at local midnight while the app is open.

## 3. Totals and averages (`RideTotals`)

| Value | Rule |
|---|---|
| Distance, moving time, elapsed time, elevation gain | sums |
| Max speed | maximum of ride maxima |
| **Average speed** | **total distance ÷ total moving time** (weighted). Never the mean of ride averages, never elapsed time. Distance of a ride with no moving time counts in totals but not in the average. Null (shown as "–") when there is no moving time |
| Average distance per ride | total distance ÷ ride count |

Example: 10 km in 20 min plus 30 km in 120 min gives 17.1 km/h. The mean of the two ride averages would be 22.5 km/h.

## 4. Progress report (`ProgressReportBuilder`)

| Period | Buckets shown | Goal per bucket |
|---|---|---|
| Daily | last 7 days | daily goal |
| Weekly | last 8 weeks | weekly goal |
| Monthly | last 12 months | none: there is no monthly goal setting |

The last bucket is the current period, and periods without rides are true zeros. The speed chart leaves a **gap**, not a zero, for periods without moving time.

## 5. Goals (`GoalSummary`)

- **Today**: today's distance against the daily goal. **This week**: the week's distance against the weekly goal. Progress is a raw ratio and may exceed 100 %.
- **Streak**: consecutive days (or weeks) meeting the goal. It ends with the current period if that is already met, otherwise with the previous one, because an unfinished day does not break a streak.
- Days of the current week meeting the daily goal; buckets meeting their goal among those shown.
- A goal ≤ 0 is never met.

## 6. Personal records (`PersonalRecordFinder`)

Longest ride, longest moving time, fastest average speed, top speed, most elevation gain, best day, best week, best month, and longest streak of consecutive riding days.

- Fastest average counts only rides of at least 5 km and 10 minutes moving, so a short noisy ride cannot hold it.
- On a tie the earlier ride keeps the record.
- Records with no qualifying ride are absent; nothing is invented.
- Top speed is the ride's stored maximum, which is already the filtered value (median of a window, TRACKING_ENGINE.md).

## 7. Where it is shown

- **Progress**: period selector; summary (distance, rides, moving time, weighted average speed, elevation, average per ride, previous period); goals; distance chart with goal line; average-speed chart; records.
- **Home**: today, this week by day, daily goal, latest rides.
- **History** (M5): totals of the filtered rides and each ride's average, with the same rules (counted statuses, local start date, weighted average). See DECISIONS D-038.
- **Ride Details** (M5): the ride's average is recomputed as distance ÷ moving time ("–" without moving time), like everywhere else.
- Charts are dependency-free Canvas components with a full spoken description (D-033).

## 8. Tests

`domain:analytics`, 29 tests:
- `RideTotalsTest`
- `CalendarBoundaryTest`: midnight, week start, month and leap day, year-spanning week, spring-forward and fall-back days, a DST-gap day, zone change, travelling.
- `ProgressReportTest`
- `PersonalRecordsTest`

Plus use-case, ViewModel, Compose and end-to-end tests (TESTING.md §5b).

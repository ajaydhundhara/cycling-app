# VELO — Product Requirements

**Tagline:** Ride More. Go Further.
**Type:** Personal cycling fitness and activity tracker for Android. Not a social network.

## 1. Goals (priority order)

1. Accurate cycling measurements.
2. Reliable background GPS tracking.
3. An excellent, glanceable live dashboard.
4. Offline-first operation — no account, backend, or internet required.
5. Attractive, intuitive UI.
6. Long-term fitness progress tracking.

Quality of tracking, data integrity and UX take precedence over feature count.

## 2. Non-goals (MVP)

Firebase or any remote database, login/accounts, subscriptions, social features, voice announcements, mandatory internet, multiple bicycles, cloud backup.

## 3. Users and core jobs

A solo rider who wants to (a) record a ride reliably with the phone in a pocket or on the handlebar, (b) read speed/distance/time at a glance while riding, (c) review past rides, and (d) see progress against personal goals.

## 4. Features

| Area | Requirements | Milestone |
|---|---|---|
| Navigation | Home, Ride, History, Progress, Profile tabs; Ride Preparation, Live Ride, Ride Details, Sensor Management, Bicycle, Export, Settings screens; active ride reachable from anywhere | 1, 4 |
| Home | Greeting + date; today's distance, average speed, moving time, ride count; daily goal progress; weekly distance chart; recent rides; latest route preview; Start cycling. All from local data; meaningful empty states | 1 (skeleton), 2/5/6 |
| Ride Preparation | Tracking source (GPS / Sensors / Hybrid), GPS and sensor status, bicycle + wheel circumference, map placeholder, Start. Sensor-only requires a speed sensor; unavailable sources explained with alternatives | 1 (skeleton), 3/4/7 |
| Live Ride | Current speed (largest), distance, elapsed + moving time, average and max speed, GPS/BLE status, route/map placeholder, Pause/Resume/Finish; ~1 Hz updates; survives screen lock and app switching; high contrast | 4 |
| History | Reverse-chronological cards (date, distance, duration, avg/max speed, mode, route preview); filters: 7 days, 30 days, custom range | 5 |
| Ride Details | Route with start/finish; distance; moving/elapsed time; avg/max speed; speed, elevation, cadence, heart-rate charts where available; source; export GPX/CSV; delete. No fabricated routes for sensor-only rides | 5, 8 |
| Progress | Daily / Weekly / Monthly; totals, averages, elevation gain, goal completion; distance, speed, frequency, monthly and goal charts; personal records | 6 |
| Profile & Settings | Theme, units, daily/weekly goals, GPS settings, sensor management, wheel circumference, keep screen awake, export, privacy, about | 1 (core), 3/7/8 |
| Bluetooth | CSC (0x1816) speed/cadence, heart rate (0x180D); scan, connect, decode, rollover, reconnection; GPS fallback in hybrid mode | 7 |
| Export | GPX 1.1 and CSV (summary + track) via Storage Access Framework; one ride, all rides, date range | 8 |

## 5. Measurement rules (summary)

- Internal units: metres, m/s, milliseconds, UTC `Instant`.
- Distance: Haversine between validated fixes (GPS) or wheel revolutions × circumference (BLE).
- Average speed = total distance / **moving** time — never mean of per-ride averages, never elapsed time.
- Durations from a monotonic clock.
- Invalid or suspicious data is rejected, never smoothed into fabricated values.

Details: [TRACKING_ENGINE.md](TRACKING_ENGINE.md), [BLUETOOTH.md](BLUETOOTH.md).

## 6. Privacy

All data stays on the device. No network permission. Location history is excluded from Android backup. Background location permission is not requested by default; tracking runs in a foreground service started by an explicit user action.

## 7. Success criteria

- A 2-hour ride with the screen off records continuously with no gaps caused by the app.
- Distance within ~2% of a reference GPS device on open roads (to be validated on real devices).
- No ride is silently lost when the process is killed; it is recovered or marked interrupted.
- Live dashboard readable in direct sunlight (high-contrast mode).

# Tracking Engine

Status: **Engine, GPS pipeline, location provider and recovery implemented (M3). Foreground service and live-ride UI in M4.** The engine is not reachable from the UI yet: Start stays disabled until the service exists (DECISIONS D-017).

## 1. Components

| Component | Module | Responsibility |
|---|---|---|
| `LocationProvider` (`start()`, `stop()`, `locationUpdates()`, `availability`, `refreshAvailability()`) | interface: `domain:repository`; impl: `core:location` `FusedLocationProvider` | Fused Location, `PRIORITY_HIGH_ACCURACY`, 1 s interval. Forwards every fix unfiltered as a framework-free `LocationSample`; missing optional fields map to `null`, never 0. `start()` throws `LocationUnavailableException` if permission is missing/approximate or location is off |
| `AndroidLocationAvailability` | core:location | Permission (precise / approximate / denied) + system location switch. Switch changes via `PROVIDERS_CHANGED`; permission is re-read on `refreshAvailability()` (screen resume, after the dialog) |
| `MonotonicClock` | interface: `domain:repository`; impl: `core:location` `AndroidMonotonicClock` | `SystemClock.elapsedRealtimeNanos()`, the same time base as `Location.elapsedRealtimeNanos` |
| `GpsTrackProcessor` + `Haversine`, `SpeedCalculator`, `MovementDetector`, `MaxSpeedTracker`, `ElevationGainCalculator` | domain:calculation (pure Kotlin) | Per-fix filtering and aggregation, §3 |
| `RideTrackingEngine` (`start(mode)`, `pause()`, `resume()`, `finish()`, `recover()`, `state: StateFlow<LiveRideState>`) | core:tracking (pure Kotlin, D-014) | State machine, 1 Hz ticker, persistence batching, recovery |
| `RideTrackingService` | service:ride-tracking (M4) | Foreground service hosting the engine |

## 2. State machine

```
IDLE ──start(GPS_ONLY)──▶ ACTIVE ──pause──▶ PAUSED ──resume──▶ ACTIVE
                            │                  │
                            └─────finish───────┴──(one transaction)──▶ IDLE   (ride COMPLETED)
process death while ACTIVE/PAUSED ──next launch── recover() ──▶ PAUSED (rider resumes or finishes)
```

Every operation is serialised by a mutex and returns a typed result instead of throwing:

| Call | Results |
|---|---|
| `start` | `Started(id)` · `InvalidState` · `UnsupportedMode` (SENSORS_ONLY / HYBRID until M7, D-018) · `LocationUnavailable` |
| `pause` / `resume` | `Success` · `InvalidState` · `LocationUnavailable` (resume) |
| `finish` | `Finished(id)` · `InvalidState` · `PersistenceFailed` — the ride is kept PAUSED with all its data and finish can be retried |
| `recover` | `NothingToRecover` · `Recovered(id)` · `Discarded` (pointer to a deleted ride is cleared) · `InvalidState` |

Pausing stops location updates (no battery use while paused); resuming starts a new segment. Distance and moving time never accumulate while paused.

## 3. GPS pipeline (per fix, `GpsTrackProcessor`)

Defaults live in `GpsFilterConfig`; the engine takes them from `TrackingEngineConfig` (provided in `AppModule`).

1. **Coordinate validity**: finite; lat ∈ [-90, 90]; lon ∈ [-180, 180]; not (0, 0). → `INVALID_COORDINATE`
2. **Staleness**: fix older than **10 s** by the monotonic clock. → `STALE`
3. **Order / duplicates**: earlier than the last accepted fix → `OUT_OF_ORDER`; less than **200 ms** after it (including identical re-deliveries) → `DUPLICATE`.
4. **Accuracy**: missing accuracy or worse than **25 m** → `INACCURATE`. The first fix of a segment, which anchors distance, needs at most **20 m**.
5. **Signal gap**: more than **15 s** since the last accepted fix → start a new segment; no distance is bridged across the gap.
6. **Distance**: Haversine (R = 6 371 008.8 m) from the last accepted fix.
7. **Jump detection**: implied speed above **30 m/s** (108 km/h), with the displacement larger than the two fixes' combined accuracy → `JUMP`; the last good point is kept. After **3** consecutive jumps the new position is accepted as the anchor of a new segment, so a real relocation, such as leaving a tunnel, recovers. Jump distance is never added.
8. **Speed**: Doppler speed when its accuracy is ≤ **2 m/s** (or not reported); otherwise distance ÷ Δt (monotonic).
9. **Movement**: hysteresis, starting at ≥ **1.0 m/s** and stopping after **3 s** below **0.5 m/s**.
10. **Aggregates**: distance and moving time (monotonic Δt) are added only while moving. Max speed is the largest **median of 3** consecutive speeds, which suppresses single spikes. Elevation gain uses a **3 m** dead band.

**Signal state** (`GpsSignal`): `OFF` (not active) · `ACQUIRING` (no accepted fix yet) · `GOOD` · `WEAK` (fixes are arriving but rejected for accuracy) · `LOST` (no accepted fix for more than 15 s).

Every accepted fix is preserved as a `RideTrackPoint` with its raw coordinates, altitude, accuracy, the chosen speed, the wall-clock `recordedAt`, and its segment number.

## 4. Time

- All durations and speeds use monotonic nanoseconds (`elapsedRealtimeNanos`, which includes deep sleep). Wall-clock changes and time-zone changes cannot distort a ride.
- Wall-clock `Instant` (UTC) is used only for stored timestamps (start, end, point time) and to measure the length of a process death during recovery.
- **Elapsed** = time since start, including pauses. **Moving** = the sum of moving intervals, excluding pauses and stops. **Average speed** = distance ÷ moving time.

## 4a. Persistence

Batch writes go through `RideRepository.checkpoint` every 20 points or 10 s, and on every pause/resume. Each write is one transaction (DATABASE.md §5). A failed batch write never stops tracking: the points stay buffered and are retried, and `persistenceFailures` counts failures for diagnostics.

## 5. Hybrid / sensor modes

See [BLUETOOTH.md](BLUETOOTH.md#hybrid-rules). Speed source per sample is recorded so analytics and exports remain explainable.

## 6. Foreground service requirements

- Started only from a visible activity in response to the Start button (Android 12+ background-start restrictions; Android 14+ requires the location permission to be granted before `startForeground` with type `location`).
- `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` requested from Ride Preparation (implemented M3, `core:permissions`); `ACCESS_BACKGROUND_LOCATION` not requested (foreground service with while-in-use permission suffices).
- `POST_NOTIFICATIONS` requested on Android 13+; the ride still records if denied (notification hidden from shade).
- Partial wake lock is not used; fused location + foreground service keeps delivery. Battery saver / OEM killers are tested on real devices (TESTING.md).

## 7. Recovery (implemented)

`recover()` reads the `tracking_state` pointer. If its ride exists, the engine restores the totals, the segment number and the point count from Room and resumes in **PAUSED** with `recoveredFromInterruption = true`. The rider then chooses Resume or Finish; nothing is silently discarded.

- Elapsed time = stored elapsed + the wall-clock gap since the last checkpoint. The ride was in progress, so the dead time counts as elapsed but **never as moving time**.
- Points received after the last checkpoint (at most one batch window) are lost. The next resume starts a new segment.
- A pointer to a ride that no longer exists is cleared (`Discarded`).

Calling `recover()` on app start and on service restart (`START_STICKY`) is wired in M4.

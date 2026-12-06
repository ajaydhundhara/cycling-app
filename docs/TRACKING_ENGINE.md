# Tracking Engine

Status: **Engine, GPS pipeline, location provider and recovery (M3). Foreground service, notification, live dashboard and launch/restart recovery (M4).** Verified on the JVM and Robolectric only; the real-device protocol (TESTING.md §7) has not been run yet.

## 1. Components

| Component | Module | Responsibility |
|---|---|---|
| `LocationProvider` (`start()`, `stop()`, `locationUpdates()`, `availability`, `refreshAvailability()`) | interface: `domain:repository`; impl: `core:location` `FusedLocationProvider` | Fused Location, `PRIORITY_HIGH_ACCURACY`, 1 s interval. Forwards every fix unfiltered as a framework-free `LocationSample`; missing optional fields map to `null`, never 0. `start()` throws `LocationUnavailableException` if permission is missing/approximate or location is off |
| `AndroidLocationAvailability` | core:location | Permission (precise / approximate / denied) + system location switch. Switch changes via `PROVIDERS_CHANGED`; permission is re-read on `refreshAvailability()` (screen resume, after the dialog) |
| `MonotonicClock` | interface: `domain:repository`; impl: `core:location` `AndroidMonotonicClock` | `SystemClock.elapsedRealtimeNanos()`, the same time base as `Location.elapsedRealtimeNanos` |
| `GpsTrackProcessor` + `Haversine`, `SpeedCalculator`, `MovementDetector`, `MaxSpeedTracker`, `ElevationGainCalculator` | domain:calculation (pure Kotlin) | Per-fix filtering and aggregation, §3 |
| `RideTrackingEngine` (`start(mode)`, `pause()`, `resume()`, `finish()`, `recover()`, `state: StateFlow<LiveRideState>`) | core:tracking (pure Kotlin, D-014) | State machine, 1 Hz ticker, persistence batching, recovery |
| `RideSessionController` | port: `domain:repository`; impl: `service:ride-tracking` `ServiceRideSessionController` | What the UI calls (via use cases). Runs the engine command and keeps the service in the foreground while a ride exists |
| `RideTrackingService` | service:ride-tracking | Location foreground service: keeps the process alive and recording with the screen off or in another app; persistent notification with Pause/Resume/Finish; stops itself when the engine is IDLE |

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

Implemented in M7 (DECISIONS D-024). The engine feeds GPS fixes and decoded CSC notifications into `RideMetricsProcessor`. The processor decides per interval which source credits distance and speed. The rules are in [BLUETOOTH.md §7](BLUETOOTH.md#7-modes-and-hybrid-rules--ridemetricsprocessor).

- **Start**: sensor modes need a saved CSC sensor (sensors only: one that reports wheel revolutions) → otherwise `NoSensor`. Sensors only also needs Bluetooth on and `BLUETOOTH_CONNECT` → otherwise `BluetoothUnavailable(availability)`. Hybrid starts with Bluetooth off and runs on GPS until the sensor connects. Location updates start only for modes that use GPS. The wheel circumference is read once (D-027).
- **Connections**: requested as client `ride-tracking` at start and recovery, kept while paused, released on finish.
- **Notifications** are processed only while ACTIVE. Undecodable values increment `sensorDecodeFailures`. Pause/resume breaks the segment, so sensor counters re-baseline.
- **Ticker** (1 s) also settles pending GPS credit when a sensor goes stale.
- **Live state** adds `cadenceRpm`, `speedSource` and `sensorSignal` (`OFF`, `BLUETOOTH_UNAVAILABLE`, `CONNECTING`, `RECONNECTING`, `NO_DATA`, `RECEIVING`).
- **Persistence**: sensor samples (≤ 1 per device per second, with speed source) are written after each checkpoint and before finishing.

## 6. Foreground service (implemented, M4)

Lifecycle (D-021):

```
Start (Ride Setup, app visible) ─▶ engine.start() ─Started─▶ startForegroundService(SHOW)
                                                              └▶ onStartCommand: startForeground(type=location) FIRST, then observe engine
engine state ─▶ notification (≈1 Hz, silent, ongoing)      engine IDLE ─▶ stopForeground(REMOVE) + stopSelf
notification Pause/Resume/Finish ─▶ PendingIntent.getService ─▶ engine command (serialised, in order)
system kills process mid-ride ─▶ START_STICKY restart, null intent ─▶ startForeground("Restoring") ─▶ engine.recover() ─▶ PAUSED or stop
app launch ─▶ MainActivityViewModel ─▶ recover() ─▶ Recovered ─▶ service SHOW + open live dashboard
```

- The engine is an app-scoped singleton; the service hosts nothing itself but keeps the process in the foreground. Location updates are delivered by Fused Location to the engine whether or not an activity exists.
- `startForeground` is always the first thing `onStartCommand` does (Android requires it within seconds of `startForegroundService`, and on a sticky restart). If Android refuses it (`ForegroundServiceStartNotAllowedException` or a revoked permission `SecurityException`), an active ride is **paused** (not silently recorded without protection) and the service stops; the ride stays saved and the app offers Resume/Finish.
- Notification commands run strictly in order (a mutex), so a slow earlier command cannot overwrite a newer result (found by a flaky test, fixed in M4).
- Problems from notification actions are shown in the notification text: "Location is unavailable…" (resume refused), "The ride could not be saved. Tap Finish to try again." (finish failed, ride kept paused).
- Tapping the notification opens the app on the live dashboard (`EXTRA_OPEN_LIVE_RIDE`).

Requirements kept:

- Started only from a visible activity in response to the Start button (Android 12+ background-start restrictions; Android 14+ requires the location permission to be granted before `startForeground` with type `location`).
- `ACCESS_FINE_LOCATION` + `ACCESS_COARSE_LOCATION` requested from Ride Preparation (implemented M3, `core:permissions`); `ACCESS_BACKGROUND_LOCATION` not requested (foreground service with while-in-use permission suffices).
- `POST_NOTIFICATIONS` requested on Android 13+; the ride still records if denied (notification hidden from shade).
- Manifest (merged from `service:ride-tracking`): `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, the service with `foregroundServiceType="location"`, `exported="false"`.
- Partial wake lock is not used; fused location + foreground service keeps delivery. Battery saver / OEM killers must be tested on real devices (TESTING.md §7): **not yet done**.

## 7. Recovery (implemented)

`recover()` reads the `tracking_state` pointer. If its ride exists, the engine restores the totals, the segment number and the point count from Room and resumes in **PAUSED** with `recoveredFromInterruption = true`. The rider then chooses Resume or Finish; nothing is silently discarded.

- Elapsed time = stored elapsed + the wall-clock gap since the last checkpoint. The ride was in progress, so the dead time counts as elapsed but **never as moving time**.
- Points received after the last checkpoint (at most one batch window) are lost. The next resume starts a new segment.
- A pointer to a ride that no longer exists is cleared (`Discarded`).

Wired in M4: on app launch (`MainActivityViewModel`, opens the dashboard when a ride was recovered) and on a sticky service restart (null intent). `recover()` is mutex-guarded and returns `InvalidState` when a ride is already loaded, so both paths may run safely.

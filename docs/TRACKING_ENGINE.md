# Tracking Engine

Status: **Design. Implementation in Milestones 3 (engine) and 4 (service).**

## 1. Components

| Component | Module | Responsibility |
|---|---|---|
| `LocationProvider` (`start()`, `stop()`, `locationUpdates(): Flow<LocationSample>`) | core:location | Wraps `FusedLocationProviderClient` (high accuracy, 1 s interval, 0 m min distance). Emits framework-free samples |
| Calculations (Haversine, speed, filters, moving time) | domain:calculation | Pure Kotlin, exhaustively unit tested |
| `RideTrackingEngine` (`start(mode)`, `pause()`, `resume()`, `finish()`, `recover()`, `state: StateFlow<LiveRideState>`) | core:tracking | State machine + measurement pipeline + persistence batching |
| `RideTrackingService` | service:ride-tracking | Foreground service (type `location`, and `connectedDevice` for BLE), notification with Pause/Resume/Finish, hosts the engine |

## 2. State machine

```
IDLE ──start──▶ ACTIVE ──pause──▶ PAUSED ──resume──▶ ACTIVE
                  │                  │
                  └──────finish──────┴──▶ FINISHING ──(tx)──▶ COMPLETED
process death while ACTIVE/PAUSED ──next launch──▶ recover() ──▶ PAUSED (user decides) or INTERRUPTED
```

Invalid transitions are rejected and logged; the engine never silently discards a session.

## 3. GPS pipeline (per fix)

1. **Timestamp** — use `elapsedRealtimeNanos` of the fix; drop fixes older than the previous accepted one or > 10 s stale.
2. **Coordinate validity** — finite, lat ∈ [-90, 90], lon ∈ [-180, 180], not (0,0).
3. **Accuracy** — reject `horizontalAccuracy` > 25 m (tunable); first fix requires ≤ 20 m.
4. **Duplicates** — same timestamp or zero displacement within accuracy → update time only.
5. **Distance** — Haversine (R = 6 371 008.8 m) from last accepted point.
6. **Jump detection** — implied speed > 30 m/s (108 km/h) or displacement much larger than accuracy-adjusted expectation → reject, keep last good point; after N consecutive rejections, re-anchor (signal re-acquired) without adding the jump distance.
7. **Speed** — prefer Doppler `speed` when `hasSpeed()` and its accuracy is reasonable; else distance/Δt. Smoothed with a short window for display only; max speed computed from a 3-sample median to suppress spikes.
8. **Movement state** — moving if speed ≥ 1.0 m/s (hysteresis: stop below 0.5 m/s for ≥ 3 s).
9. **Aggregates** — distance adds only while moving and not paused; moving time accumulates monotonic Δt while moving.
10. **Publish** `LiveRideState` (conflated StateFlow, ≈1 Hz).
11. **Persist** accepted point into batch buffer.

GPS signal loss: no accepted fix for > 5 s → status `SEARCHING`; > 15 s → `LOST`. Distance across a gap is **not** interpolated; the next point starts a new segment.

## 4. Time

- Durations: `SystemClock.elapsedRealtime()` (monotonic, includes deep sleep) via an injected `MonotonicClock`.
- Timestamps stored: wall-clock `Instant` (UTC) for each point.
- Elapsed = finish − start − 0 (pauses included); moving = Σ moving intervals excluding pauses.

## 5. Hybrid / sensor modes

See [BLUETOOTH.md](BLUETOOTH.md#hybrid-rules). Speed source per sample is recorded so analytics and exports remain explainable.

## 6. Foreground service requirements

- Started only from a visible activity in response to the Start button (Android 12+ background-start restrictions; Android 14+ requires the location permission to be granted before `startForeground` with type `location`).
- `ACCESS_FINE_LOCATION` requested at ride start; `ACCESS_BACKGROUND_LOCATION` not requested (foreground service with while-in-use permission suffices).
- `POST_NOTIFICATIONS` requested on Android 13+; the ride still records if denied (notification hidden from shade).
- Partial wake lock is not used; fused location + foreground service keeps delivery. Battery saver / OEM killers are tested on real devices (TESTING.md).

## 7. Recovery

On app start and service restart (`START_STICKY`), `recover()` reads `tracking_state`; an ACTIVE session whose process died is restored as PAUSED with a banner offering Resume or Finish. Recovered gaps are segment breaks.

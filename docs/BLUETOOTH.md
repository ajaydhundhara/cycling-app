# Bluetooth Cycling Sensors

Status: **Design. Implementation in Milestone 7.**

## 1. Supported GATT profiles

| Profile | Service | Characteristic | Use |
|---|---|---|---|
| Cycling Speed and Cadence | 0x1816 | CSC Measurement 0x2A5B (notify) | Wheel and crank revolutions |
| | | CSC Feature 0x2A5C (read) | Bit 0 wheel data, bit 1 crank data |
| Heart Rate | 0x180D | HR Measurement 0x2A37 (notify) | BPM |

Sensor types: speed-only, cadence-only, combined CSC, heart-rate.

## 2. Permissions

- Android 12+ (API 31+): `BLUETOOTH_SCAN` (with `neverForLocation`) and `BLUETOOTH_CONNECT`.
- Android 8–11: `BLUETOOTH`, `BLUETOOTH_ADMIN`, and `ACCESS_FINE_LOCATION` for scanning.
- Bluetooth disabled → prompt `ACTION_REQUEST_ENABLE`; denial leaves GPS-only available.

## 3. Decoding CSC Measurement (0x2A5B)

```
flags (uint8): bit0 wheel present, bit1 crank present
[wheel] cumulativeWheelRevs uint32, lastWheelEventTime uint16 (1/1024 s)
[crank] cumulativeCrankRevs uint16, lastCrankEventTime uint16 (1/1024 s)
```
Little-endian. Between two notifications:

- Δrevs = (cur − prev) mod 2³² (wheel) or mod 2¹⁶ (crank) — **rollover-safe**.
- Δt = (cur − prev) mod 2¹⁶, in 1/1024 s — **rollover-safe** (wraps every 64 s).
- Δt = 0 with Δrevs = 0 → no new event (sensor repeats); keep last value but decay to 0 after ~3 s of no events.
- Speed (m/s) = Δwheelrevs × circumference_m / (Δt / 1024).
- Cadence (rpm) = Δcrankrevs × 60 / (Δt / 1024).
- Sanity: reject speed > 30 m/s, cadence > 250 rpm; reject a negative/huge Δ caused by sensor reset (counter decrease without wrap pattern) and re-anchor.

Notification intervals are **not** assumed to be 1 s; all maths uses the event times inside the payload.

## 4. Decoding Heart Rate (0x2A37)

flags bit0: 0 → uint8 BPM, 1 → uint16 BPM. Bits 1–4: contact/energy/RR fields (skipped by offset). Reject 0 or > 250 bpm.

## 5. Connection management

Scan with service-UUID filters; connect with `autoConnect=false` first, then `true` for background reconnection; request MTU not needed. Exponential backoff reconnect (1, 2, 4, … 30 s) during an active ride. All GATT operations serialised through a single queue (Android allows one outstanding operation per connection).

## 6. Hybrid rules

- Speed: BLE wheel speed when a valid sample is ≤ 3 s old; otherwise GPS speed. **Never sum or average BLE and GPS speed.**
- Distance: in hybrid mode, BLE wheel distance while BLE is valid, GPS distance otherwise (per interval, no double counting).
- Route: always GPS.
- Cadence and heart rate: independent of speed source.
- Sensor-only mode: requires a paired sensor exposing wheel data (CSC Feature bit 0); no route is recorded and no coordinates are fabricated.

## 7. Wheel circumference

Stored in `bicycle_settings.wheel_circumference_mm` (default 2105 mm, 700×25c). Settings offers common tyre presets plus manual entry (1000–3000 mm).

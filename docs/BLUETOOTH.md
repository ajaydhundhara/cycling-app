# Bluetooth Cycling Sensors

Status: **Cycling Speed and Cadence (CSC) implemented in Milestone 7. Not verified with any real sensor.**

> **Hardware compatibility: none claimed.** No physical sensor, phone or emulator was available during development. Everything below is built from the Bluetooth SIG *Cycling Speed and Cadence Service 1.0* / *Profile 1.0* byte layout and checked against **synthetic** notification fixtures. No sensor brand or model has been tested. The app says so in Sensor management. The real-device protocol (§10) must be run before any compatibility statement is made.

## 1. Scope

| Profile | Service | Characteristic | Status |
|---|---|---|---|
| Cycling Speed and Cadence | 0x1816 | CSC Measurement 0x2A5B (notify) | ✅ M7 |
| | | CSC Feature 0x2A5C (read, optional to read) | ✅ M7 |
| Heart Rate | 0x180D | HR Measurement 0x2A37 | ❌ Not implemented. M7 asked for CSC only; HR is deferred (DECISIONS D-030). `SensorType.HEART_RATE` exists in the schema but is never created. |

CSC sensor types: speed-only (wheel), cadence-only (crank), combined. A sensor's type comes from its CSC Feature characteristic. If the feature cannot be read, Sensor management infers the type from the data actually received during the test connection. It never guesses (D-026).

## 2. Modules

| Layer | Module | Contents |
|---|---|---|
| Pure maths | `domain:calculation` `csc/` | `CscProtocol` (UUIDs), `CscDecoder`, `WheelRevolutionProcessor`, `CrankRevolutionProcessor`, `CscMath`, `CscProcessorConfig` |
| Pure tracking | `domain:calculation` `RideMetricsProcessor` | GPS + sensor accounting for every mode (§7) |
| Ports | `domain:repository` `sensor/` | `BluetoothAvailabilityProvider`, `SensorScanner`, `SensorConnectionManager`, `SensorNotification` |
| Android | `core:bluetooth` | `AndroidBluetoothAvailability`, `AndroidSensorScanner`, `AndroidSensorConnectionManager`, `GattSensorLink`, `GattOperationQueue`, `ReconnectPolicy`, `CscCaptureLog` |
| Permissions UI | `core:permissions` | `bluetoothPermissions`, `rememberBluetoothPermissionRequest`, enable/settings intents |
| Use cases | `domain:usecase` `SensorUseCases.kt` | availability, scan, saved sensors, save/forget, preview, wheel circumference |
| UI | `feature:sensor-management` | scan, test connection, save, forget, wheel circumference |

## 3. Permissions

| Android | Scan | Connect |
|---|---|---|
| 12+ (API 31+) | `BLUETOOTH_SCAN` (`neverForLocation`) | `BLUETOOTH_CONNECT` |
| 8–11 | `BLUETOOTH`, `BLUETOOTH_ADMIN` (manifest, `maxSdkVersion=30`) + location permission | no runtime permission |

- `uses-feature android.hardware.bluetooth_le required="false"`: the app installs on phones without BLE; those show "Bluetooth LE is not supported" and keep GPS mode.
- Permissions are asked only from Sensor management (scan + connect) and from Ride Setup when a sensor mode is selected (connect). Permanent denial shows "Open app settings".
- Bluetooth off → `ACTION_REQUEST_ENABLE` (falls back to Bluetooth settings).
- The ride foreground service adds the `connectedDevice` type for sensor modes (D-029).

## 4. Decoding CSC Measurement (0x2A5B) — `CscDecoder`

```
flags uint8: bit0 wheel data present, bit1 crank data present, bits 2–7 reserved (ignored)
[wheel] cumulative wheel revolutions uint32, last wheel event time uint16 (1/1024 s)
[crank] cumulative crank revolutions uint16, last crank event time uint16 (1/1024 s)
little-endian
```

- An empty value, or a flag announcing data that is not there, is a decode **error** (`EMPTY`, `TRUNCATED_WHEEL_DATA`, `TRUNCATED_CRANK_DATA`). Partial results are never returned. Trailing bytes are ignored.
- During a ride, undecodable notifications are counted (`sensorDecodeFailures`) and dropped. They never stop the ride.
- CSC Feature (0x2A5C): uint16; bit0 wheel, bit1 crank, bit2 multiple sensor locations.

## 5. Revolution processing — `WheelRevolutionProcessor`, `CrankRevolutionProcessor`

All maths uses the **event times inside the payload**, never the notification arrival interval.

- Δrevs = (cur − prev) mod 2³² (wheel) / mod 2¹⁶ (crank); Δt = (cur − prev) mod 2¹⁶ ticks of 1/1024 s. Counter rollover is handled by modular arithmetic (`floorMod`).
- **Repeated event** (Δt = 0): `NoNewEvent`; the last speed/cadence is held, then decays to 0 after 3 s without a new event (stop detection).
- **Speed** = Δwheel × circumference ÷ (Δt / 1024). **Cadence** = Δcrank × 60 ÷ (Δt / 1024).
- **Baseline** (no distance credited) on: first reading, more than 60 s since the previous notification or event (the uint16 event time may have wrapped, so the interval is ambiguous), Δt = 0 with Δrevs > 0 (invalid), or an implausible result (> 27.8 m/s ≈ 100 km/h, or > 250 rpm). A sensor reset (battery change, counters back to 0) appears as a huge modular Δ and lands here.
- Wheel revolutions are credited as distance only when they are plausible. After a long gap the revolutions since the last event are counted but no speed is reported for that interval (`speedMps = null`).

Tuning: `CscProcessorConfig` (max speed, max cadence, stop timeouts, max event gap).

## 6. Connections — `core:bluetooth`

- **Scanning**: `BluetoothLeScanner` with a service-UUID filter (0x1816), `SCAN_MODE_LOW_LATENCY`, only while Sensor management is open and at most 20 s per scan. Results are merged by address and sorted by RSSI. Scan errors map to `ScanFailure`.
- **Connection manager** (`AndroidSensorConnectionManager`, singleton): clients (`"ride-tracking"`, `"preview:<address>"`) each request a set of addresses; the manager keeps a link open for the union and closes links nobody requests. A ride and a test connection can share one link (D-028).
- **Link** (`GattSensorLink`): `connectGatt(autoConnect = false, TRANSPORT_LE)` → service discovery → find 0x1816 / 0x2A5B / CCCD 0x2902 (missing → state `UNSUPPORTED`, no retry) → read 0x2A5C if present → enable notifications (`setCharacteristicNotification` + CCCD write; API 33 API on 33+, legacy otherwise) → `CONNECTED`.
- **GATT queue** (`GattOperationQueue`): one outstanding operation per connection, each with a 10 s timeout. A disconnect fails the pending operation.
- **Reconnect**: after any failure or disconnect, retry with exponential backoff 1, 2, 4 … 30 s (`ReconnectPolicy`), indefinitely while requested. The state is `RECONNECTING` with the attempt number. While Bluetooth is off or permission is missing the state is `WAITING_FOR_BLUETOOTH`, and the link reconnects when it comes back. This differs from the earlier design (`autoConnect = true` for background reconnection): explicit backoff gives a visible, bounded state machine; see D-028.
- **Connection epoch**: every successful connection increments an epoch carried by each notification. The ride processor resets a sensor's counters when the epoch changes, so revolutions are never computed across a reconnect.
- **Notification values are copied** before leaving the callback (Android reuses the characteristic buffer on older APIs) and stamped with the monotonic clock (`MonotonicClock`, elapsed realtime).

## 7. Modes and hybrid rules — `RideMetricsProcessor`

| Mode | Distance & speed | Route | Cadence | Needs |
|---|---|---|---|---|
| GPS only | GPS (unchanged `GpsTrackProcessor`) | GPS | — | location |
| Sensors only | wheel sensor | **none** (no coordinates are fabricated) | crank sensor if present | a saved sensor that reports wheel revolutions; Bluetooth ready |
| Hybrid | wheel sensor while *live*, GPS otherwise | GPS | crank sensor if present | location; sensor optional at start |

- **Live** = a decodable notification from a wheel-reporting sensor within the last 5 s (`SensorMetricsConfig.liveTimeoutNanos`).
- **No double counting**: each time interval is credited by exactly one source. While the sensor is live, GPS distance increments that start after the last sensor reading are held as *pending*. The next sensor reading discards them, because the sensor covered that interval. If the sensor goes stale instead, the pending GPS distance is credited (`settlePending`, called every second). **BLE and GPS speeds are never summed or averaged.**
- **Return of the sensor**: the first reading after a gap, a reconnect (new epoch) or a pause/resume only sets a baseline. GPS keeps crediting until then, so the interval is not counted twice.
- **Multiple sensors**: one wheel-reporting device is the authority; another takes over when it goes stale. Cadence comes from the most recent live crank data.
- `speedSource` (`SENSOR` / `GPS`) is shown on the dashboard in hybrid and stored on every sensor sample.
- Sensor samples (`ride_sensor_sample`) are written at most once per device per second, alongside the GPS checkpoints. A sensor forgotten during a ride is written with `sensor_id = NULL`.

Known limitations (also in TASK_STATUS):
- In sensors-only mode, distance during a notification gap of more than 60 s is lost, because the uint16 event time is ambiguous. The revolutions are kept when the sensor returns within 60 s.
- In hybrid mode, up to one GPS interval can be lost at the moment the sensor drops out.
- A sensor that is live but wrong (wrong circumference, magnet slipping) cannot be detected.
- The wheel circumference is read when a ride starts; a change applies to the next ride (D-027).

## 8. Wheel circumference

Stored in `bicycle_settings.wheel_circumference_mm` (default 2105 mm, 700×25C). It is edited in Sensor management, reached from Settings, Profile and Ride Setup. The editor offers presets (700×23C 2096, 700×25C 2105, 700×28C 2136, 700×32C 2155, 26×2.00 2055 mm) and manual entry, validated to 1000–3000 mm. The presets are the common published roll-out figures; measuring the real roll-out is more accurate.

## 9. Decoder fixtures

`domain/calculation/src/test/resources/csc/*.csc`, replayed by `CscFixtureReplayTest`:

```
# origin: SYNTHETIC ... NOT recorded from a real sensor
# circumference_mm: 2105
# expect.<key>: <value>
<received_ms> <characteristic value as hex bytes>
```

| Fixture | Exercises |
|---|---|
| `steady_wheel_25kmh` | wheel-only, event-time wrap (twice) |
| `combined_30kmh_90rpm` | combined wheel + crank |
| `crank_only_rollover` | uint16 crank counter rollover |
| `wheel_uint32_rollover` | uint32 wheel counter rollover |
| `stop_and_go` | repeated events, stop decay, restart |
| `sensor_reset` | counters back to zero (re-baseline, no distance spike) |
| `malformed` | empty and truncated values among valid ones |

**All current fixtures are synthetic.** They come from `tools/csc-fixtures/generate_csc_fixtures.py` (deterministic; re-run it to regenerate) and say so in their header. The request was for *recorded* fixtures, but none could be recorded without hardware. The capture path below is built so that real recordings can be added without code changes.

### Capturing real notifications

1. Debug build on a phone. Run `adb shell setprop log.tag.VeloCsc DEBUG`.
2. Sensor management → Test the sensor (or record a ride). Each notification is logged by `CscCaptureLog` as `<address> <ms since connect> <hex>`.
3. `adb logcat -s VeloCsc > capture.txt`. Strip the address column and add the header with `origin: RECORDED <sensor model, firmware, date>`, the circumference, and `expect.*` values measured independently (for example a known distance on a measured course, or a counted number of wheel turns).
4. Save it as `src/test/resources/csc/<model>_<scenario>.csc` and add a case to `CscFixtureReplayTest`.

Logging is off unless the log tag is enabled, and it contains only the sensor address and counter bytes.

## 10. Real-device test protocol (not yet run)

For each sensor (at least one speed-only, one cadence-only and one combined, from different vendors) on Android 8, 12, 14 and the latest version:

1. Scan finds the sensor (wheel turned to wake it); the name and type shown are correct.
2. The test connection shows speed / cadence that match a reference head unit within ±2 %.
3. Save; ride 5 km in sensors-only mode on a measured course: distance within ±1 % with a measured circumference.
4. Hybrid: switch the sensor off mid-ride → "Speed from GPS" within ~5 s, no distance jump; switch back on → sensor resumes, no double count.
5. Walk out of range and back → `Reconnecting` → reconnected without user action.
6. Turn Bluetooth off mid-ride → warning on the dashboard and in the notification; on → reconnects.
7. Screen locked for 30 minutes in sensors-only mode → recording continues (`connectedDevice` foreground service).
8. Battery change / sensor reset mid-ride → no distance spike.
9. Capture notifications (§9) and commit them as `RECORDED` fixtures.

Only after this is run may a sensor be listed as compatible, together with the Android version and phone it was verified on.

# VELO — Battery and power

> Status (Milestone 8): **static review only.** No battery measurement has been made on any
> device. Every number below is a configuration value read from the code, not a measured drain.
> The device profiling protocol in §3 has not been run yet.

## 1. Where the power goes during a ride

| Consumer | Setting in the code | Notes |
|---|---|---|
| GPS (fused location) | `PRIORITY_HIGH_ACCURACY`, 1 s interval, 1 s minimum interval (`FusedLocationProvider`) | Largest expected cost. 1 Hz is what the speed, distance and auto-pause logic need (see TRACKING_ENGINE.md). Not tuned down without device data. |
| GPS while paused | Location updates are removed on pause (`RideTrackingEngine.pause → stopCollecting → locationProvider.stop()`) and requested again on resume | No GPS cost while paused. |
| Sensors-only rides | No location request at all (`mode.usesGps` is false) | |
| BLE sensors during a ride | GATT notifications only; no scanning during a ride | The connection manager reconnects with back-off (BLUETOOTH.md). |
| BLE scan | Only from Sensor management, started by the user, `SCAN_MODE_LOW_LATENCY`, stopped after 20 s | Short, user-initiated window. Low-latency mode is chosen so pairing finds the sensor quickly. |
| Engine ticker | 1 s (`TrackingEngineConfig.tickMillis`), runs while a ride is active or paused | Keeps elapsed time moving on screen and in the notification. A coroutine `delay`; no wake lock. |
| Database writes | Batched: every 20 points or 10 s, plus on pause, resume and finish (`flushPointCount`, `flushIntervalMillis`) | One transaction per checkpoint, not per fix. |
| Ride notification | Updated only when its text changes (at most about once a second) | **Changed in M8**, see §2. |
| Screen | Kept on during a ride only if the user enables "Keep screen awake" (default on) | The display is often the biggest drain when it is on. Users can turn it off in Settings. |
| Home calendar ticker | Fires once per minute, only while the Home screen is collected (`WhileSubscribed(5 s)`) | Not active during a ride in the background. |
| Wake locks / alarms / WorkManager | None | The foreground service keeps the process alive; the CPU wakes on location and BLE callbacks. |

## 2. Change made in Milestone 8

**Notification updates were deduplicated.** Before M8 the foreground service rebuilt and reposted
the ride notification on every engine state emission: every GPS fix, every sensor update and every
tick. That could be several posts a second, and most of them had the same text. Each post costs an
IPC to the system server and a remote-view inflation in System UI. The service now maps each state
to its rendered `RideNotificationContent` and posts only when the content changes
(`distinctUntilChanged`). The elapsed time is shown to the second, so it still updates about once a
second. `RideNotificationTest` checks that changes the notification does not show (speed, a
sub-second change, a distance change below display precision) give equal content.

The size of the saving has **not been measured**.

## 3. Device profiling protocol (not yet run)

Run it on at least one real phone (ideally one older mid-range device and one current device),
using a **signed release build** (see RELEASE.md), unplugged, with the screen-awake setting both on
and off.

1. Charge to 100 %, then unplug. Reset the stats:
   `adb shell dumpsys batterystats --reset` (connect over Wi-Fi ADB, or disconnect USB after
   resetting so that charging does not distort the results).
2. Record a 60-minute GPS-only ride outdoors with the screen off. Note the start and end battery %.
3. Repeat with: the screen kept on; hybrid mode with one CSC sensor; a ride with 10 minutes paused.
4. After each run: `adb bugreport velo-run.zip` and load it into Battery Historian. Check:
   - GPS is off during the paused period;
   - there are no wake locks held by `com.velo.app`;
   - the number of CPU wake-ups roughly matches 1 Hz location delivery and nothing more.
5. Android Studio's Power Profiler (on Pixel devices with ODPM) can split the drain between GPS,
   display, CPU and radio for one run. Record it for the GPS-only, screen-off case.
6. Record the results in a table here: device, Android version, mode, screen, duration, % used and
   %/hour.

Acceptance (proposed, not yet agreed): a 1-hour screen-off GPS ride uses no more than about
8–10 % on a current mid-range phone. If it uses more, the first thing to try is a 2 s GPS
interval at moving speeds, which would be an architectural change and would be recorded in
DECISIONS.md first.

## 4. Not covered

- No measurement on any device or Android version.
- The effect of OEM battery savers (Samsung, Xiaomi and others) on the foreground service is
  unknown. If a vendor kills the service, crash recovery (TRACKING_ENGINE.md) restores the ride as
  paused; it does not prevent the gap.

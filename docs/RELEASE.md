# VELO — Release

> Status (Milestone 8): the release build, R8 and signing are **build-verified only**. Signing was
> tested with a throwaway key made for the test, never with a real upload key. **The signed release
> APK has never been installed or launched on a device.** Nothing has been uploaded to Play.

## 1. Signing

Signing material is never committed. `.gitignore` excludes `keystore.properties`, `*.jks` and
`*.keystore`.

1. Create an upload key once and keep it, with its passwords, outside the repository (for example
   in a password manager plus an offline backup). If it is lost, Play App Signing can reset the
   upload key; without Play App Signing a lost key means no more updates.
   ```bash
   keytool -genkeypair -v -keystore ../velo-release.jks -alias velo -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Copy `keystore.properties.example` to `keystore.properties` in the project root and fill it in.
   A relative `storeFile` is resolved against the folder that holds `keystore.properties`.
3. Build:
   ```bash
   ./gradlew bundleRelease assembleRelease
   ```
   To keep the properties file elsewhere (CI), pass its path:
   `./gradlew bundleRelease -Pvelo.signing.properties=/secure/path/keystore.properties`.

Behaviour (`app/build.gradle.kts`):
- No properties file: the release build is produced **unsigned** (`app-release-unsigned.apk`), so
  CI and contributors can still build it.
- A properties file with a missing key (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or
  a `storeFile` that does not exist: the build **fails** and names what is missing. It never falls
  back to an unsigned or debug-signed build.

Check a signed output:
```bash
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```
```bash
jarsigner -verify app/build/outputs/bundle/release/app-release.aab
```

## 2. R8

- `isMinifyEnabled = true` and resource shrinking for release; rules in `app/proguard-rules.pro`.
- Navigation routes are `@Serializable` objects and classes; their generated serializers are kept.
  This was checked in the R8 mapping file (`RideDetailsDestination$$serializer`,
  `ExportDestination$$serializer` and others are present).
- R8 reports no missing classes (`missing_rules.txt` is not produced).
- **Not verified:** that every screen works in the minified build. This needs §4 on a device.
  Keep `app/build/outputs/mapping/release/mapping.txt` for every build you ship, to read crash
  stack traces.

## 3. Versions

- `versionCode` (integer) must increase with every upload; `versionName` is shown to users.
  Both are in `app/build.gradle.kts` (currently 1 / 0.1.0).
- Application ID `com.velo.cycling` cannot change after the first upload (DECISIONS O-3).
- targetSdk 36, compileSdk 37.1, minSdk 26 (DECISIONS D-042 for the targetSdk review).

## 4. Release checklist

1. `CHANGELOG.md`: move "Unreleased" to the new version.
2. Raise `versionCode` and set `versionName`.
3. Full verification from a clean checkout:
   ```bash
   ./gradlew clean assembleDebug assembleRelease test :app:assembleDebugAndroidTest lintDebug --no-build-cache
   ```
4. Run the instrumented tests on at least one device or emulator:
   ```bash
   ./gradlew connectedDebugAndroidTest
   ```
5. Build the signed AAB and APK (§1) and verify the signature.
6. Install the **signed release APK** on a device and run the regression checklist (§5).
7. Battery check (docs/BATTERY.md §3) for any release that changes tracking, sensors or the
   notification.
8. Archive the mapping file with the version.
9. Tag the commit (`v<versionName>`).

## 5. Regression checklist (release build on a device)

None of these have been run yet.

- First launch: no theme flash; Home empty states; no crash with no rides.
- Permissions: location denied, approximate only, then granted; notifications denied (Android 13+).
- GPS ride: start, pause, resume, finish; the notification's Pause, Resume and Finish work with the
  screen locked; summary, then Ride details, then History.
- Kill the app during a ride (`adb shell am kill com.velo.cycling`): ride restored as paused.
- High-contrast toggle on the live dashboard, in light and dark theme, outdoors in sunlight.
- Sensors: scan, test, save, a hybrid ride with the sensor switched off mid-ride.
- History filters, Ride details charts and route, delete.
- Progress daily, weekly and monthly; goals edited in Settings.
- Export each format with each scope, to local storage and a cloud provider.
- Imperial units everywhere (distance, speed, elevation in feet).
- Settings → Location settings opens the system screen.
- TalkBack pass over Home, Live ride and Ride details; font scale 200 %.
- The protocols in TESTING.md §7.

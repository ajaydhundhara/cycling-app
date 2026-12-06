# Database Design

Status: **DataStore implemented (M1). Room schema v1, DAOs and repositories implemented (M2).**

## 1. Storage split

| Store | Holds | Why |
|---|---|---|
| Room (`velo.db`) | Rides, track points, sensor devices, sensor samples, bicycle settings, tracking recovery state | Relational, queryable, transactional |
| DataStore Preferences (`user_preferences`) | Theme, units, goals, keep-awake, preferred tracking mode | Small key-value settings observed as Flow |

## 2. DataStore keys (implemented)

| Key | Type | Default | Notes |
|---|---|---|---|
| `theme` | String (enum name) | `SYSTEM` | Unknown values fall back to default |
| `unit_system` | String | `METRIC` | |
| `daily_goal_meters` | Double | 20 000 | Must be > 0 |
| `weekly_goal_meters` | Double | 100 000 | Must be > 0 |
| `keep_screen_awake_during_ride` | Boolean | `true` | |
| `preferred_tracking_mode` | String | `GPS_ONLY` | |

Corruption → file replaced with empty preferences (defaults). Enum constants must never be renamed without a migration.

## 3. Room schema v1 (implemented, M2)

Database `velo.db`, version 1, exported to `core/database/schemas/com.velo.core.database.VeloDatabase/1.json` (committed). Type converters: `UUID` ↔ TEXT, `Instant` ↔ INTEGER (UTC epoch ms); enums are stored by name as TEXT. `?` marks nullable columns.

### `ride_session`
id TEXT PK · started_at INTEGER · ended_at INTEGER? (null while active/paused) · status TEXT (ACTIVE/PAUSED/COMPLETED/INTERRUPTED) · tracking_mode TEXT · total_distance_meters REAL · moving_duration_millis INTEGER · elapsed_duration_millis INTEGER · average_speed_mps REAL (distance ÷ moving time) · max_speed_mps REAL · elevation_gain_meters REAL · gps_point_count INTEGER · created_at INTEGER.
Indexes: `started_at`, `status`.

### `ride_track_point`
id INTEGER PK autoincrement · ride_id TEXT → `ride_session` **ON DELETE CASCADE** · latitude REAL · longitude REAL · altitude_meters REAL? · accuracy_meters REAL? · speed_mps REAL? · recorded_at INTEGER · source TEXT (GPS/BLUETOOTH_SENSOR) · segment INTEGER.
Index: `(ride_id, recorded_at)`. `segment` increases after every pause, signal gap and re-anchor so GPX export can emit one `<trkseg>` each, and no distance is drawn across a gap. Points are returned ordered by `recorded_at, id`. Missing optional fields stay NULL; they are never stored as 0.

### `tracking_state` (recovery pointer)
Single row (id = 1): ride_id TEXT → `ride_session` CASCADE · status TEXT · tracking_mode TEXT · elapsed_duration_millis INTEGER · moving_duration_millis INTEGER · last_checkpoint_at INTEGER (wall clock, used to measure how long the process was dead).
Written in the same transaction as every batch of points; cleared by `finishRide` and `markInterrupted`. Index: `ride_id`.

### `sensor_device`
id TEXT PK · display_name TEXT · device_address TEXT (**unique**) · sensor_type TEXT · service_uuid TEXT · is_paired INTEGER · last_connected_at INTEGER?

### `ride_sensor_sample`
id INTEGER PK autoincrement · ride_id TEXT → `ride_session` CASCADE · sensor_id TEXT? → `sensor_device` **SET NULL** (forgetting a sensor keeps ride history) · recorded_at INTEGER · speed_mps REAL? · cadence_rpm INTEGER? · heart_rate_bpm INTEGER?
Indexes: `(ride_id, recorded_at)`, `sensor_id`. Written from Milestone 7.

### `bicycle_settings`
Single row (id = 1): wheel_circumference_mm INTEGER · bicycle_name TEXT · updated_at INTEGER. With no row, the repository returns the default 2105 mm (700×25c), "My bike". Updates are validated: 1000–3000 mm, non-blank name.

## 4. Repositories (implemented)

| Interface (`domain:repository`) | Implementation (`core:database`) | Notes |
|---|---|---|
| `RideRepository` | `RoomRideRepository` | Ride queries as Flow, track points, plus the recovery pointer (see D-015) |
| `BicycleSettingsRepository` | `RoomBicycleSettingsRepository` | Defaults when empty; validates |
| `SensorDeviceRepository` | `RoomSensorDeviceRepository` | Used from M7 |

`observeRides(statuses)` defaults to COMPLETED and orders newest first. `observeRidesStartedBetween(from, to)` is start-inclusive, end-exclusive (used for local-day/week buckets in M6).

Sensor `upsert` is insert-or-update **by id** inside a transaction. Room's `@Upsert` is deliberately not used: it turns any unique-constraint failure into an update by primary key, which would silently drop a second device that reuses an address. A duplicate address now fails loudly.

## 5. Write strategy (implemented)

All ride writes are `@Transaction` DAO methods:

| Call | One transaction |
|---|---|
| `startRide(session, recovery)` | insert ride · set recovery pointer |
| `checkpoint(session, newPoints, recovery)` | update aggregates (fails if the ride row is missing → whole transaction rolls back) · insert points · update recovery pointer |
| `finishRide(session, newPoints)` | final aggregates + COMPLETED · insert last points · clear recovery pointer |
| `markInterrupted(id, endedAt)` | status INTERRUPTED, keeps all data · clear pointer if it refers to this ride |

The tracking engine buffers accepted points and calls `checkpoint` every **20 points or 10 s** (whichever first), and on every pause/resume. A failed write keeps the points buffered and retries on the next flush. Maximum loss on process death is one batch window (≤ 10 s of points). Points belonging to another ride are rejected before writing.

## 6. Migrations

`exportSchema = true`; schemas committed under `core/database/schemas/`. `VeloDatabase.ALL_MIGRATIONS` is empty at v1. `SchemaAndDeviceTest` builds a database from the committed v1 JSON with `MigrationTestHelper` and validates it against the entities, so any entity change without a version bump and schema export fails the test. Every future version ships a `Migration` and a migration test. Destructive migration is never enabled.

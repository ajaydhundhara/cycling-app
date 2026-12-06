# Database Design

Status: **DataStore implemented (M1). Room planned for Milestone 2.**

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

## 3. Room entities (planned, M2)

Type converters: `UUID` ↔ String, `Instant` ↔ Long (epoch millis, UTC), enums ↔ String.

### `ride_session`
| Column | Type | Notes |
|---|---|---|
| id | TEXT (UUID) PK | |
| started_at | INTEGER | UTC epoch ms, **indexed** |
| ended_at | INTEGER? | null while active |
| status | TEXT | ACTIVE/PAUSED/COMPLETED/INTERRUPTED, **indexed** |
| tracking_mode | TEXT | |
| total_distance_meters | REAL | |
| moving_duration_millis | INTEGER | monotonic-derived |
| elapsed_duration_millis | INTEGER | |
| average_speed_mps | REAL | distance / moving time |
| max_speed_mps | REAL | |
| elevation_gain_meters | REAL | |
| gps_point_count | INTEGER | |
| created_at | INTEGER | |

### `ride_track_point`
id INTEGER PK autoincrement · ride_id TEXT FK→ride_session ON DELETE CASCADE · latitude REAL · longitude REAL · altitude_meters REAL? · accuracy_meters REAL? · speed_mps REAL? · recorded_at INTEGER · source TEXT. **Index (ride_id, recorded_at).** Also a `segment` INTEGER column (proposed) to mark GPS gaps/pauses for GPX `<trkseg>` splitting.

### `sensor_device`
id TEXT PK · display_name · device_address (unique) · sensor_type · service_uuid · is_paired · last_connected_at?

### `ride_sensor_sample`
id INTEGER PK · ride_id FK CASCADE · sensor_id FK → sensor_device (SET NULL) · recorded_at · speed_mps? · cadence_rpm? · heart_rate_bpm?. **Index (ride_id, recorded_at).**

### `bicycle_settings`
Single row (id = 1): wheel_circumference_mm INTEGER (default 2105 = 700×25c) · bicycle_name · updated_at.

### `tracking_state`
Single row describing the active session for crash/process-death recovery: ride_id, status, mode, last persisted aggregate values, last monotonic checkpoint, last wall-clock checkpoint, paused flag. Written on every batch flush and every state transition.

## 4. Write strategy

- Track points and sensor samples are buffered in memory and inserted in batches (every ~10 s or 20 points, and on pause/finish).
- Aggregates on `ride_session` are updated together with each batch in one transaction.
- Finalisation (`finish`) runs in a single transaction: flush buffers → final aggregates → status COMPLETED → clear `tracking_state`.
- Max data loss on process death: one batch window.

## 5. Migrations

`exportSchema = true`, schemas committed under `core/database/schemas/`. Every version bump ships a `Migration` plus a `MigrationTestHelper` test. Destructive migration is never enabled.

# Export (GPX / CSV)

Status: **Implemented in Milestone 8 (export scope). Verified by automated tests only. Not yet tried with a real file picker, cloud provider or third-party app on a device.**

## 1. Mechanism

- **Storage Access Framework**: `ACTION_CREATE_DOCUMENT` with a suggested file name and MIME type, one document per export (`feature:export`, contract `CreateDocument`). The user picks the location (device storage, SD card, or a provider such as Drive). VELO requests **no storage permission**: the URI grant covers exactly the one document.
- **Writing**: `SafExportDocumentSink` (`core:platform`) opens the document with mode `"wt"` (falls back to `"w"`) on the IO dispatcher. It writes through a 64 KiB buffered UTF-8 writer **without BOM**, streaming ride by ride, so nothing is held in memory as one string.
- **Failure handling**: any failure (open, write, close, or cancellation when the user leaves the screen) deletes the partial document where the provider allows it (`DocumentsContract.deleteDocument`). Write failures are reported as "Export failed". Cancellation is not reported as a failure.
- **Entry points**: Profile and Settings (all rides selected), and Ride Details' "Export this ride" (that ride preselected through `ExportDestination(rideId)`; M5).
- **Which rides**: completed and interrupted rides. A ride still being recorded is never exported. Interrupted rides keep their data and carry `status=INTERRUPTED` in the summary.

Code: writers in `core:export` (pure Kotlin: `GpxWriter`, `CsvWriter`, `RideSummaryCsv`, `TrackPointCsv`, `ExportValues`); planning and writing in `domain:usecase` (`PlanExportUseCase`, `ExportRidesUseCase`, `ObserveExportableRidesUseCase`); the port `ExportDocumentSink` in `domain:repository`.

## 2. Scopes and planning

| Scope | Rides |
|---|---|
| All rides | every completed or interrupted ride |
| Date range | rides that **started** on local dates `first..last` (inclusive) in the **current** time zone. Bounds are `first.atStartOfDay(zone)` to `(last + 1).atStartOfDay(zone)`, so DST days of 23 or 25 hours are covered exactly |
| One ride | the chosen ride |

Before the picker opens, `PlanExportUseCase` resolves the scope and shows the ride count, the GPS point count and the file name. It blocks the export with a reason when:
- there are no rides (`NO_RIDES`);
- the format needs a route and no ride in scope has GPS points, e.g. sensor-only rides (`NO_ROUTE`);
- the range ends before it starts (`INVALID_RANGE`);
- the ride is missing or still recording (`RIDE_NOT_FOUND`).

Rides without GPS points are left out of GPX and track-point exports, and the plan says how many.

File names: `velo-ride-20260601-0930.gpx`, `velo-rides-all-20260610-summary.csv`, `velo-rides-20260501-20260531-trackpoints.csv`. Dates use the local zone.

## 3. GPX 1.1

```xml
<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="VELO" xmlns="http://www.topografix.com/GPX/1/1"
     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
     xsi:schemaLocation="http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd">
  <metadata><name>Ride 2026-06-01 09:30</name><time>2026-06-10T10:00:00.000Z</time></metadata>
  <trk><name>Ride 2026-06-01 09:30</name><type>cycling</type>
    <trkseg>
      <trkpt lat="52.5200000" lon="13.4050000"><ele>34.00</ele><time>2026-06-01T07:30:00.250Z</time></trkpt>
    </trkseg>
  </trk>
</gpx>
```

- One `<trk>` per ride. Several rides in one file are several tracks. `metadata/time` is the export time.
- One `<trkseg>` per stored segment. A new segment starts after a pause or a GPS gap (TRACKING_ENGINE.md), so no line is drawn across missing data.
- Points are written exactly as stored. Nothing is interpolated, smoothed or invented.
- Coordinates: 7 decimals, `.` decimal separator in every locale. Longitude 180° is written as −180° (the schema range is `[-180, 180)`). Points outside WGS84 ranges are skipped and counted. They cannot occur from the GPS pipeline.
- `<ele>` only when altitude is known. Times are ISO-8601 UTC with milliseconds.
- Names are XML-escaped. Characters XML 1.0 cannot represent are dropped.
- Speed, accuracy and sensor data are not in GPX: GPX 1.1 has no element for them and no extension schema is used. They are available in the track-point CSV.

**Validation**: tests validate every generated document against the **official GPX 1.1 XSD**. The schema was downloaded from topografix.com and is kept in `core:export` test fixtures (`gpx-1.1.xsd`). A negative test proves the validator rejects invalid documents.

## 4. CSV

RFC 4180, as follows:
- Comma separator and CRLF after every record, including the last.
- UTF-8 without BOM.
- Fields are quoted only when they contain a comma, quote, CR or LF; quotes inside them are doubled.
- Numbers use fixed-point with `.` in every locale, never exponent notation.
- Missing values are empty cells, never `0`.
- SI units are named in the headers.

No field contains user-entered text, so CSV formula injection does not apply.

**Ride summary** (one row per ride, oldest first)

| Column | Meaning |
|---|---|
| `ride_id` | UUID |
| `status` | `COMPLETED` or `INTERRUPTED` |
| `tracking_mode` | `GPS_ONLY`, `SENSORS_ONLY`, `HYBRID` |
| `start_time_utc`, `end_time_utc` | ISO-8601 UTC with ms; end empty if unknown |
| `start_time_local` | local wall time with offset in the current zone, e.g. `2026-06-01T09:30:00+02:00` |
| `distance_m` | 1 decimal |
| `moving_time_s`, `elapsed_time_s` | 3 decimals (ms precision) |
| `average_speed_mps` | distance ÷ moving time, 3 decimals; empty without moving time |
| `max_speed_mps` | 3 decimals |
| `elevation_gain_m` | 1 decimal |
| `gps_point_count` | stored GPS points |

**Track points** (one row per stored GPS point, rides oldest first, points in recording order)

`ride_id, segment, timestamp_utc, latitude, longitude, altitude_m, speed_mps, accuracy_m, source`. Coordinates have 7 decimals. Altitude, speed and accuracy are empty when unknown.

The columns differ from the earlier design in DECISIONS D-035: `status`, `start_time_local`, `gps_point_count` and `segment` were added, and times carry milliseconds.

**Validation**: tests parse every generated file with a strict RFC 4180 parser (test fixtures). It rejects a BOM, bare LF, unbalanced quotes and ragged rows.

## 5. Not covered

- **Bulk export to a folder** (`OpenDocumentTree`, several files at once): one file per export instead. Summary and track points are two exports.
- **Sensor samples** (cadence, sensor speed) are stored but not exported.
- **Device verification**: the picker, cloud providers that upload on close, and import into third-party apps have not been tried on a device.

# Export (GPX / CSV)

Status: **Design. Implementation in Milestone 8.**

## 1. Mechanism

Storage Access Framework: `ActivityResultContracts.CreateDocument` (single file) or `OpenDocumentTree` (bulk). No storage permissions needed. Writing happens on the IO dispatcher, streamed (no whole-file strings in memory).

## 2. GPX 1.1

```xml
<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="VELO" xmlns="http://www.topografix.com/GPX/1/1"
     xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
     xsi:schemaLocation="http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd">
  <metadata><name>…</name><time>2026-06-01T07:30:00Z</time></metadata>
  <trk><name>…</name><type>cycling</type>
    <trkseg>
      <trkpt lat="52.520008" lon="13.404954"><ele>34.0</ele><time>2026-06-01T07:30:01Z</time></trkpt>
    </trkseg>
  </trk>
</gpx>
```
- Coordinates with `Locale.ROOT`, ≥ 6 decimals; times ISO-8601 UTC with `Z`.
- `<ele>` only when altitude exists.
- New `<trkseg>` after pauses or GPS gaps > 30 s.
- XML-escaped names. Validated in tests by parsing and checking namespace, ordering and schema-required elements.
- Sensor-only rides: GPX export is disabled with an explanation (no route exists).

## 3. CSV

RFC 4180: comma separator, `\r\n` line endings, UTF-8 without BOM, fields quoted when containing comma/quote/newline, decimal point `.` regardless of locale, SI units in headers.

**Ride summary** — `ride_id,start_time_utc,end_time_utc,distance_m,moving_duration_s,elapsed_duration_s,average_speed_mps,max_speed_mps,elevation_gain_m,tracking_mode`

**Ride track** — `ride_id,timestamp_utc,latitude,longitude,altitude_m,speed_mps,accuracy_m,source` (empty cells for nulls).

## 4. Scopes

One ride (GPX or CSV), all rides (summary CSV + track CSV), date range (local calendar boundaries), summary only, route only.

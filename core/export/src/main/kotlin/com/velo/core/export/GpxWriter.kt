package com.velo.core.export

import com.velo.core.model.RideTrackPoint
import java.time.Instant

/**
 * Streaming GPX 1.1 writer (http://www.topografix.com/GPX/1/1).
 *
 * Usage: [begin], then [track] once per ride, then [end]. Each ride is a `<trk>`; each stored
 * segment (split by pauses or GPS gaps) is a `<trkseg>`, so no straight line is drawn across
 * missing data. Points are written exactly as stored: nothing is interpolated or smoothed.
 * Output is validated against the official XSD in tests.
 */
class GpxWriter(private val out: Appendable, private val creator: String = "VELO") {
    private var state = State.NEW

    /** Points dropped because their coordinates were outside the WGS84 range (should never happen). */
    var invalidPointsSkipped: Int = 0
        private set
    var pointsWritten: Int = 0
        private set

    fun begin(name: String?, time: Instant?) {
        check(state == State.NEW) { "begin() called twice" }
        out.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        out.append("""<gpx version="1.1" creator="""").append(escape(creator)).append('"')
            .append(""" xmlns="http://www.topografix.com/GPX/1/1"""")
            .append(""" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"""")
            .append(""" xsi:schemaLocation="http://www.topografix.com/GPX/1/1 http://www.topografix.com/GPX/1/1/gpx.xsd">""")
            .append('\n')
        if (name != null || time != null) {
            out.append("  <metadata>")
            name?.let { out.append("<name>").append(escape(it)).append("</name>") }
            time?.let { out.append("<time>").append(ExportValues.utc(it)).append("</time>") }
            out.append("</metadata>\n")
        }
        state = State.OPEN
    }

    /** Writes one `<trk>`. [points] must be in recording order. */
    fun track(name: String, points: List<RideTrackPoint>) {
        check(state == State.OPEN) { "track() outside begin()/end()" }
        out.append("  <trk><name>").append(escape(name)).append("</name><type>cycling</type>\n")
        var currentSegment: Int? = null
        for (point in points) {
            if (!isValid(point)) {
                invalidPointsSkipped++
                continue
            }
            if (point.segment != currentSegment) {
                if (currentSegment != null) out.append("    </trkseg>\n")
                out.append("    <trkseg>\n")
                currentSegment = point.segment
            }
            out.append("      <trkpt lat=\"").append(ExportValues.decimal(point.latitude, 7))
                .append("\" lon=\"").append(ExportValues.decimal(normaliseLongitude(point.longitude), 7)).append("\">")
            point.altitudeMeters?.takeIf { it.isFinite() }?.let { out.append("<ele>").append(ExportValues.decimal(it, 2)).append("</ele>") }
            out.append("<time>").append(ExportValues.utc(point.recordedAt)).append("</time></trkpt>\n")
            pointsWritten++
        }
        if (currentSegment != null) out.append("    </trkseg>\n")
        out.append("  </trk>\n")
    }

    fun end() {
        check(state == State.OPEN) { "end() without begin()" }
        out.append("</gpx>\n")
        state = State.CLOSED
    }

    private enum class State { NEW, OPEN, CLOSED }

    companion object {
        private fun isValid(p: RideTrackPoint) =
            p.latitude.isFinite() && p.longitude.isFinite() && p.latitude in -90.0..90.0 && p.longitude in -180.0..180.0

        /** GPX longitude is `[-180, 180)`: 180° is written as the same meridian, -180°. */
        private fun normaliseLongitude(lon: Double) = if (lon == 180.0) -180.0 else lon

        /** XML 1.0 text/attribute escaping; characters XML 1.0 cannot represent are dropped. */
        fun escape(text: String): String = buildString(text.length) {
            for (c in text) {
                when {
                    c == '&' -> append("&amp;")
                    c == '<' -> append("&lt;")
                    c == '>' -> append("&gt;")
                    c == '"' -> append("&quot;")
                    c == '\'' -> append("&apos;")
                    c == '\t' || c == '\n' || c == '\r' || c >= ' ' && c != '￾' && c != '￿' -> append(c)
                    else -> Unit // control characters are not allowed in XML 1.0
                }
            }
        }
    }
}

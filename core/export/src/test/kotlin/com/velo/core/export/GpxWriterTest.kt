package com.velo.core.export

import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideTrackPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.time.Instant
import java.util.Locale
import java.util.UUID

class GpxWriterTest {
    private val gpxNs = "http://www.topografix.com/GPX/1/1"
    private val rideId = UUID.fromString("00000000-0000-0000-0000-000000000001")
    private val defaultLocale = Locale.getDefault()

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun point(i: Int, segment: Int = 0, lat: Double = 52.52 + i * 0.0001, lon: Double = 13.405, ele: Double? = 34.0 + i) =
        RideTrackPoint(
            rideId = rideId,
            latitude = lat,
            longitude = lon,
            altitudeMeters = ele,
            accuracyMeters = 4f,
            speedMps = 5.5,
            recordedAt = Instant.parse("2026-06-01T07:30:00Z").plusMillis(i * 1_000L + 250),
            source = MeasurementSource.GPS,
            segment = segment,
        )

    private fun write(block: GpxWriter.() -> Unit): Pair<String, GpxWriter> {
        val sb = StringBuilder()
        val writer = GpxWriter(sb)
        writer.block()
        return sb.toString() to writer
    }

    @Test
    fun `single ride is schema-valid GPX 1_1 with one trkseg per stored segment`() {
        val points = (0 until 3).map { point(it, 0) } + (3 until 5).map { point(it, 1) } + listOf(point(5, 3))
        val (xml, writer) = write {
            begin("Ride 2026-06-01 09:30", Instant.parse("2026-06-01T07:30:00Z"))
            track("Ride 2026-06-01 09:30", points)
            end()
        }
        ExportValidation.validateGpx(xml)

        val doc = ExportValidation.parseXml(xml)
        val root = doc.documentElement
        assertEquals("gpx", root.localName)
        assertEquals(gpxNs, root.namespaceURI)
        assertEquals("1.1", root.getAttribute("version"))
        assertEquals("VELO", root.getAttribute("creator"))
        val segs = doc.getElementsByTagNameNS(gpxNs, "trkseg")
        assertEquals(3, segs.length)
        assertEquals(listOf(3, 2, 1), (0 until segs.length).map { (segs.item(it) as Element).getElementsByTagNameNS(gpxNs, "trkpt").length })
        assertEquals(6, writer.pointsWritten)

        val first = doc.getElementsByTagNameNS(gpxNs, "trkpt").item(0) as Element
        assertEquals("52.5200000", first.getAttribute("lat"))
        assertEquals("13.4050000", first.getAttribute("lon"))
        assertEquals("34.00", first.getElementsByTagNameNS(gpxNs, "ele").item(0).textContent)
        assertEquals("2026-06-01T07:30:00.250Z", first.getElementsByTagNameNS(gpxNs, "time").item(0).textContent)
        assertEquals("cycling", doc.getElementsByTagNameNS(gpxNs, "type").item(0).textContent)
    }

    @Test
    fun `several rides become several tracks and the document stays valid`() {
        val (xml, _) = write {
            begin("VELO rides", Instant.parse("2026-06-01T07:30:00Z"))
            track("A", listOf(point(0), point(1)))
            track("B", listOf(point(2, segment = 4)))
            end()
        }
        ExportValidation.validateGpx(xml)
        assertEquals(2, ExportValidation.parseXml(xml).getElementsByTagNameNS(gpxNs, "trk").length)
    }

    @Test
    fun `elevation is omitted when unknown and never invented`() {
        val (xml, _) = write {
            begin(null, null)
            track("No altitude", listOf(point(0, ele = null), point(1, ele = Double.NaN)))
            end()
        }
        ExportValidation.validateGpx(xml)
        assertFalse(xml.contains("<ele>"))
        assertFalse("no empty metadata element", xml.contains("<metadata>"))
    }

    @Test
    fun `names are XML-escaped and control characters dropped`() {
        val name = "Tom & Jerry's <\"fast\"> ride\u0001"
        val (xml, _) = write {
            begin(name, null)
            track(name, listOf(point(0)))
            end()
        }
        ExportValidation.validateGpx(xml)
        val doc = ExportValidation.parseXml(xml)
        assertEquals("Tom & Jerry's <\"fast\"> ride", doc.getElementsByTagNameNS(gpxNs, "name").item(1).textContent)
    }

    @Test
    fun `numbers use a decimal point in every locale`() {
        Locale.setDefault(Locale.GERMANY)
        val (xml, _) = write {
            begin("x", null)
            track("x", listOf(point(0, lat = -33.8688, lon = 151.2093, ele = 1234.5678)))
            end()
        }
        ExportValidation.validateGpx(xml)
        assertTrue(xml.contains("""lat="-33.8688000" lon="151.2093000""""))
        assertTrue(xml.contains("<ele>1234.57</ele>"))
        assertFalse(xml.contains("1234,57"))
    }

    @Test
    fun `longitude 180 is written as -180 and invalid coordinates are skipped`() {
        val (xml, writer) = write {
            begin("x", null)
            track("x", listOf(point(0, lon = 180.0), point(1, lat = 91.0), point(2, lon = Double.NaN), point(3, lat = -90.0, lon = -180.0)))
            end()
        }
        ExportValidation.validateGpx(xml)
        assertEquals(2, writer.pointsWritten)
        assertEquals(2, writer.invalidPointsSkipped)
        assertTrue(xml.contains("""lon="-180.0000000""""))
    }

    @Test
    fun `a track whose points were all invalid is still valid GPX`() {
        val (xml, _) = write {
            begin("x", null)
            track("x", listOf(point(0, lat = Double.NaN)))
            end()
        }
        ExportValidation.validateGpx(xml)
        assertFalse(xml.contains("<trkseg>"))
    }

    @Test(expected = AssertionError::class)
    fun `the validator rejects a document that breaks the schema`() {
        // Guards the guard: an out-of-range latitude and a misplaced element must fail validation.
        ExportValidation.validateGpx(
            """<?xml version="1.0" encoding="UTF-8"?><gpx version="1.1" creator="x" xmlns="$gpxNs"><trk><trkseg><trkpt lat="95" lon="0"/></trkseg><name>late</name></trk></gpx>""",
        )
    }
}

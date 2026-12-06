package com.velo.domain.calculation.csc

import com.velo.core.model.CscFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CscDecoderTest {

    private fun decode(hex: String) = CscDecoder.decodeMeasurement(HexBytes.parse(hex))

    private fun success(hex: String) = (decode(hex) as CscDecodeResult.Success).measurement

    @Test
    fun `wheel only measurement decodes little endian fields`() {
        // flags=01, revs=0x00012345, time=0x0400 (1 s)
        val m = success("01 45 23 01 00 00 04")
        assertEquals(WheelRevolutionData(0x12345, 0x0400), m.wheel)
        assertNull(m.crank)
    }

    @Test
    fun `crank only measurement decodes`() {
        val m = success("02 0A 00 00 08")
        assertNull(m.wheel)
        assertEquals(CrankRevolutionData(10, 0x0800), m.crank)
    }

    @Test
    fun `combined measurement decodes both parts in order`() {
        val m = success("03 01 00 00 00 00 04 02 00 00 08")
        assertEquals(WheelRevolutionData(1, 1024), m.wheel)
        assertEquals(CrankRevolutionData(2, 2048), m.crank)
    }

    @Test
    fun `maximum unsigned values do not become negative`() {
        val m = success("03 FF FF FF FF FF FF FF FF FF FF")
        assertEquals(4_294_967_295L, m.wheel!!.cumulativeRevolutions)
        assertEquals(65_535, m.wheel!!.lastEventTime)
        assertEquals(65_535, m.crank!!.cumulativeRevolutions)
        assertEquals(65_535, m.crank!!.lastEventTime)
    }

    @Test
    fun `flags without data bits give an empty measurement`() {
        assertEquals(CscMeasurement(null, null), success("00"))
    }

    @Test
    fun `reserved flag bits and trailing bytes are ignored`() {
        val m = success("F1 01 00 00 00 00 04 EE")
        assertEquals(WheelRevolutionData(1, 1024), m.wheel)
        assertNull(m.crank)
    }

    @Test
    fun `truncated values are rejected entirely`() {
        assertEquals(CscDecodeResult.Failure(CscDecodeError.EMPTY), decode(""))
        assertEquals(CscDecodeResult.Failure(CscDecodeError.TRUNCATED_WHEEL_DATA), decode("01 01 00 00 00 00"))
        assertEquals(CscDecodeResult.Failure(CscDecodeError.TRUNCATED_CRANK_DATA), decode("02 01 00 00"))
        // Wheel data complete but announced crank data missing: no partial wheel result.
        assertEquals(CscDecodeResult.Failure(CscDecodeError.TRUNCATED_CRANK_DATA), decode("03 01 00 00 00 00 04 02 00"))
    }

    @Test
    fun `feature characteristic decodes capability bits`() {
        assertEquals(CscFeatures(true, false, false), CscDecoder.decodeFeature(HexBytes.parse("01 00")))
        assertEquals(CscFeatures(false, true, false), CscDecoder.decodeFeature(HexBytes.parse("02 00")))
        assertEquals(CscFeatures(true, true, true), CscDecoder.decodeFeature(HexBytes.parse("07 00")))
        assertNull(CscDecoder.decodeFeature(HexBytes.parse("03")))
    }

    @Test
    fun `hex helpers round trip`() {
        val bytes = byteArrayOf(0x03, 0x00, 0x7F, 0x80.toByte(), 0xFF.toByte())
        assertEquals("03 00 7F 80 FF", HexBytes.format(bytes))
        assertTrue(bytes.contentEquals(HexBytes.parse("03007F80FF")))
    }

    @Test
    fun `malformed fixture is rejected line by line`() {
        val fixture = CscFixture.load("malformed.csc")
        val results = fixture.notifications.map { CscDecoder.decodeMeasurement(it.second) }
        assertEquals(fixture.expect("decode_failures").toInt(), results.count { it is CscDecodeResult.Failure })
        assertEquals(fixture.expect("valid").toInt(), results.count { it is CscDecodeResult.Success })
    }
}

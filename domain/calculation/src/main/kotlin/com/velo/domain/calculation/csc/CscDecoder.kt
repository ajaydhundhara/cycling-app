package com.velo.domain.calculation.csc

import com.velo.core.model.CscFeatures

/** Wheel part of a CSC Measurement. */
data class WheelRevolutionData(
    /** Cumulative wheel revolutions, uint32 (0..4 294 967 295). */
    val cumulativeRevolutions: Long,
    /** Time of the last wheel event, uint16 in 1/1024 s (wraps every 64 s). */
    val lastEventTime: Int,
)

/** Crank part of a CSC Measurement. */
data class CrankRevolutionData(
    /** Cumulative crank revolutions, uint16 (wraps at 65 536). */
    val cumulativeRevolutions: Int,
    /** Time of the last crank event, uint16 in 1/1024 s (wraps every 64 s). */
    val lastEventTime: Int,
)

/** One decoded CSC Measurement notification; either part may be absent. */
data class CscMeasurement(val wheel: WheelRevolutionData?, val crank: CrankRevolutionData?)

enum class CscDecodeError {
    /** Zero-length value: not even a flags byte. */
    EMPTY,

    /** Flags announce wheel data but fewer than 6 bytes follow. */
    TRUNCATED_WHEEL_DATA,

    /** Flags announce crank data but fewer than 4 bytes follow. */
    TRUNCATED_CRANK_DATA,
}

sealed interface CscDecodeResult {
    data class Success(val measurement: CscMeasurement) : CscDecodeResult
    data class Failure(val error: CscDecodeError) : CscDecodeResult
}

/**
 * Decodes the CSC Measurement (0x2A5B) and CSC Feature (0x2A5C) characteristics.
 *
 * Measurement layout (little endian):
 * ```
 * [0]      flags      bit0 = wheel revolution data present, bit1 = crank revolution data present
 * wheel    uint32 cumulative wheel revolutions, uint16 last wheel event time (1/1024 s)
 * crank    uint16 cumulative crank revolutions, uint16 last crank event time (1/1024 s)
 * ```
 * Reserved flag bits and bytes after the announced fields are ignored, as the Bluetooth core
 * specification requires receivers to do for reserved-for-future-use content. A value too short
 * for the fields its flags announce is rejected as a whole: no partial data is ever returned.
 */
object CscDecoder {

    private const val WHEEL_BYTES = 6
    private const val CRANK_BYTES = 4

    fun decodeMeasurement(value: ByteArray): CscDecodeResult {
        if (value.isEmpty()) return CscDecodeResult.Failure(CscDecodeError.EMPTY)
        val flags = value[0].toInt() and 0xFF
        var offset = 1

        val wheel = if (flags and CscProtocol.FLAG_WHEEL_DATA_PRESENT != 0) {
            if (value.size < offset + WHEEL_BYTES) return CscDecodeResult.Failure(CscDecodeError.TRUNCATED_WHEEL_DATA)
            WheelRevolutionData(
                cumulativeRevolutions = value.uint32(offset),
                lastEventTime = value.uint16(offset + 4),
            ).also { offset += WHEEL_BYTES }
        } else {
            null
        }

        val crank = if (flags and CscProtocol.FLAG_CRANK_DATA_PRESENT != 0) {
            if (value.size < offset + CRANK_BYTES) return CscDecodeResult.Failure(CscDecodeError.TRUNCATED_CRANK_DATA)
            CrankRevolutionData(
                cumulativeRevolutions = value.uint16(offset),
                lastEventTime = value.uint16(offset + 2),
            )
        } else {
            null
        }
        return CscDecodeResult.Success(CscMeasurement(wheel, crank))
    }

    /** Decodes the uint16 CSC Feature bit field, or null if the value is shorter than 2 bytes. */
    fun decodeFeature(value: ByteArray): CscFeatures? {
        if (value.size < 2) return null
        val bits = value.uint16(0)
        return CscFeatures(
            wheelRevolutionData = bits and CscProtocol.FEATURE_WHEEL_REVOLUTION_DATA != 0,
            crankRevolutionData = bits and CscProtocol.FEATURE_CRANK_REVOLUTION_DATA != 0,
            multipleSensorLocations = bits and CscProtocol.FEATURE_MULTIPLE_SENSOR_LOCATIONS != 0,
        )
    }

    private fun ByteArray.uint16(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)

    private fun ByteArray.uint32(at: Int): Long = uint16(at).toLong() or (uint16(at + 2).toLong() shl 16)
}

/** Hex helpers shared by capture logging and fixtures. */
object HexBytes {
    fun format(value: ByteArray): String = value.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }

    /** Parses space-separated or contiguous hex pairs ("03 0A 00" or "030A00"). */
    fun parse(text: String): ByteArray {
        val compact = text.filterNot { it.isWhitespace() }
        require(compact.length % 2 == 0) { "Odd number of hex digits: '$text'" }
        return ByteArray(compact.length / 2) { i -> compact.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
}

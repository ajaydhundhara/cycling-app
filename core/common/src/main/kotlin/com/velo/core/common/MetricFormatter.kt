package com.velo.core.common

import com.velo.core.model.UnitSystem
import java.util.Locale
import kotlin.math.abs

/** A formatted numeric value and its unit label, rendered separately in the UI. */
data class FormattedMetric(val value: String, val unit: String)

/**
 * Formats SI values for display. Pure Kotlin so it can be unit tested and reused by
 * export code; UI layers decide typography.
 */
object MetricFormatter {

    fun distanceUnit(unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> "km"
        UnitSystem.IMPERIAL -> "mi"
    }

    fun speedUnit(unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> "km/h"
        UnitSystem.IMPERIAL -> "mph"
    }

    fun elevationUnit(unitSystem: UnitSystem): String = when (unitSystem) {
        UnitSystem.METRIC -> "m"
        UnitSystem.IMPERIAL -> "ft"
    }

    /** Elevation (gain, or an altitude) in metres or feet, whole units. */
    fun elevation(meters: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): FormattedMetric =
        FormattedMetric(String.format(locale, "%.0f", UnitConversions.elevationFromMeters(meters, unitSystem)), elevationUnit(unitSystem))

    fun distance(meters: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): FormattedMetric {
        val value = UnitConversions.distanceFromMeters(meters.coerceAtLeast(0.0), unitSystem)
        val pattern = if (value < 100) "%.2f" else "%.1f"
        return FormattedMetric(String.format(locale, pattern, value), distanceUnit(unitSystem))
    }

    fun speed(mps: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): FormattedMetric {
        val value = UnitConversions.speedFromMps(mps.coerceAtLeast(0.0), unitSystem)
        return FormattedMetric(String.format(locale, "%.1f", value), speedUnit(unitSystem))
    }

    /** Formats a duration as `H:MM:SS`, or `M:SS` below one hour. Negative input is clamped to zero. */
    fun duration(millis: Long): String {
        val totalSeconds = millis.coerceAtLeast(0L) / 1_000L
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    /** Formats a goal value in the user's unit without unnecessary decimals (e.g. "20" or "12.5"). */
    fun goalValue(meters: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): String {
        val value = UnitConversions.distanceFromMeters(meters, unitSystem)
        val rounded = Math.round(value * 10.0) / 10.0
        return if (abs(rounded - Math.round(rounded)) < 1e-9) {
            Math.round(rounded).toString()
        } else {
            String.format(locale, "%.1f", rounded)
        }
    }
}

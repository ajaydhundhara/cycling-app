package com.velo.core.common

import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class MetricFormatterTest {
    private val locale = Locale.US

    @Test
    fun `distance uses two decimals below 100 and one above`() {
        assertEquals(FormattedMetric("12.35", "km"), MetricFormatter.distance(12_345.0, UnitSystem.METRIC, locale))
        assertEquals(FormattedMetric("123.5", "km"), MetricFormatter.distance(123_456.0, UnitSystem.METRIC, locale))
        assertEquals(FormattedMetric("1.00", "mi"), MetricFormatter.distance(1_609.344, UnitSystem.IMPERIAL, locale))
    }

    @Test
    fun `elevation is metres for metric and feet for imperial`() {
        assertEquals(FormattedMetric("142", "m"), MetricFormatter.elevation(142.0, UnitSystem.METRIC, locale))
        assertEquals(FormattedMetric("466", "ft"), MetricFormatter.elevation(142.0, UnitSystem.IMPERIAL, locale))
        assertEquals(FormattedMetric("1000", "ft"), MetricFormatter.elevation(304.8, UnitSystem.IMPERIAL, locale))
        // Altitudes (chart labels) can be negative and are not clamped.
        assertEquals(FormattedMetric("-12", "m"), MetricFormatter.elevation(-12.0, UnitSystem.METRIC, locale))
    }

    @Test
    fun `negative distance and speed clamp to zero`() {
        assertEquals("0.00", MetricFormatter.distance(-5.0, UnitSystem.METRIC, locale).value)
        assertEquals("0.0", MetricFormatter.speed(-1.0, UnitSystem.METRIC, locale).value)
    }

    @Test
    fun `speed formats with unit`() {
        assertEquals(FormattedMetric("36.0", "km/h"), MetricFormatter.speed(10.0, UnitSystem.METRIC, locale))
        assertEquals(FormattedMetric("22.4", "mph"), MetricFormatter.speed(10.0, UnitSystem.IMPERIAL, locale))
    }

    @Test
    fun `duration formats minutes and hours`() {
        assertEquals("0:00", MetricFormatter.duration(0))
        assertEquals("0:59", MetricFormatter.duration(59_999))
        assertEquals("59:59", MetricFormatter.duration(3_599_000))
        assertEquals("1:00:00", MetricFormatter.duration(3_600_000))
        assertEquals("10:05:07", MetricFormatter.duration((10 * 3600 + 5 * 60 + 7) * 1000L))
        assertEquals("0:00", MetricFormatter.duration(-1_000))
    }

    @Test
    fun `goal value drops trailing zero decimals`() {
        assertEquals("20", MetricFormatter.goalValue(20_000.0, UnitSystem.METRIC, locale))
        assertEquals("12.5", MetricFormatter.goalValue(12_500.0, UnitSystem.METRIC, locale))
        assertEquals("10", MetricFormatter.goalValue(16_093.44, UnitSystem.IMPERIAL, locale))
    }
}

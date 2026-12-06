package com.velo.core.platform

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
class AndroidCalendarSourceTest {
    private val defaultZone = TimeZone.getDefault()
    private val clock = Clock.fixed(Instant.parse("2026-06-01T22:30:45Z"), ZoneId.of("UTC"))

    @After fun restore() = TimeZone.setDefault(defaultZone)

    @Test
    fun `calendar uses the given zone, truncates to the minute and takes the week start from the locale`() {
        val berlin = AndroidCalendarSource.current(clock, ZoneId.of("Europe/Berlin"), Locale.GERMANY)
        assertEquals(LocalDate.of(2026, 6, 2), berlin.today) // 00:30 local
        assertEquals(0, berlin.now.second)
        assertEquals(DayOfWeek.MONDAY, berlin.firstDayOfWeek)
        val us = AndroidCalendarSource.current(clock, ZoneId.of("America/Los_Angeles"), Locale.US)
        assertEquals(LocalDate.of(2026, 6, 1), us.today)
        assertEquals(DayOfWeek.SUNDAY, us.firstDayOfWeek)
    }

    @Test
    fun `a time zone change broadcast emits the new zone`() = runBlocking {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = AndroidCalendarSource(context, clock)
        val zones = mutableListOf<ZoneId>()
        val job = launch { source.observe().collect { zones += it.zone } }
        suspend fun settle() = repeat(20) { ShadowLooper.idleMainLooper(); yield() }

        settle()
        assertEquals(listOf(ZoneId.of("Europe/Berlin")), zones)

        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        context.sendBroadcast(Intent(Intent.ACTION_TIMEZONE_CHANGED))
        settle()
        assertEquals(listOf(ZoneId.of("Europe/Berlin"), ZoneId.of("Asia/Tokyo")), zones)
        job.cancel()
    }
}

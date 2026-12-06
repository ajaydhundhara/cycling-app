package com.velo.core.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.velo.core.model.CalendarContext
import com.velo.domain.repository.CalendarSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

/**
 * The device's current local calendar. Android resets the default time zone in the app process
 * when the user (or the network) changes it, so the zone is read again on every emission; the
 * time-zone, time, date and locale broadcasts trigger an immediate emission, and a timer emits at
 * each minute boundary so the date rolls over at local midnight.
 */
class AndroidCalendarSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val clock: Clock,
) : CalendarSource {

    override fun observe(): Flow<CalendarContext> = callbackFlow {
        fun emitNow() { trySend(current(clock, ZoneId.systemDefault(), Locale.getDefault())) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = emitNow()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        // System broadcasts reach a non-exported receiver.
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emitNow()
        val ticker = launch {
            while (true) {
                val now = clock.instant()
                delay(ChronoUnit.MILLIS.between(now, now.truncatedTo(ChronoUnit.MINUTES).plus(1, ChronoUnit.MINUTES)).coerceAtLeast(1))
                emitNow()
            }
        }
        awaitClose {
            ticker.cancel()
            context.unregisterReceiver(receiver)
        }
    }.conflate().distinctUntilChanged()

    companion object {
        /** The calendar at [clock]'s instant, truncated to the minute, in [zone] with [locale]'s week start. */
        fun current(clock: Clock, zone: ZoneId, locale: Locale): CalendarContext = CalendarContext(
            now = ZonedDateTime.ofInstant(clock.instant(), zone).truncatedTo(ChronoUnit.MINUTES),
            firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek,
        )
    }
}

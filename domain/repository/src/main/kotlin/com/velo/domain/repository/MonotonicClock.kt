package com.velo.domain.repository

/**
 * Monotonic time since boot (including deep sleep). Never goes backwards and is not
 * affected by wall-clock or time-zone changes, so all durations are measured with it.
 * On Android: `SystemClock.elapsedRealtimeNanos()`, the same base as `Location.elapsedRealtimeNanos`.
 */
fun interface MonotonicClock {
    fun elapsedRealtimeNanos(): Long
}

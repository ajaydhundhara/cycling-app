package com.velo.core.location

import android.os.SystemClock
import com.velo.domain.repository.MonotonicClock
import javax.inject.Inject

/** Boot-time clock: same time base as `Location.elapsedRealtimeNanos`, unaffected by wall-clock changes. */
class AndroidMonotonicClock @Inject constructor() : MonotonicClock {
    override fun elapsedRealtimeNanos(): Long = SystemClock.elapsedRealtimeNanos()
}

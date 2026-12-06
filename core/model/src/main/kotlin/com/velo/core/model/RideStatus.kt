package com.velo.core.model

/** Lifecycle state of a persisted ride session. */
enum class RideStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,

    /** The process died or the ride could not be finalised normally; data is kept. */
    INTERRUPTED,
}

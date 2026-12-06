package com.velo.core.model

import java.util.UUID

sealed interface StartResult {
    data class Started(val rideId: UUID) : StartResult
    data class InvalidState(val current: TrackingStatus) : StartResult

    /** The mode needs a saved sensor (sensor-only: one that reports wheel revolutions). */
    data object NoSensor : StartResult

    /** Sensor-only mode needs Bluetooth on and the connect permission. */
    data class BluetoothUnavailable(val availability: BluetoothAvailability) : StartResult
    data class LocationUnavailable(val reason: String) : StartResult
}

sealed interface TransitionResult {
    data object Success : TransitionResult
    data class InvalidState(val current: TrackingStatus) : TransitionResult
    data class LocationUnavailable(val reason: String) : TransitionResult
}

sealed interface FinishResult {
    data class Finished(val rideId: UUID) : FinishResult
    data class InvalidState(val current: TrackingStatus) : FinishResult

    /** The final write failed. The ride is kept PAUSED with all its data; finish can be retried. */
    data class PersistenceFailed(val reason: String) : FinishResult
}

sealed interface RecoveryResult {
    data object NothingToRecover : RecoveryResult

    /** The interrupted ride was restored in the PAUSED state; the rider chooses to resume or finish. */
    data class Recovered(val rideId: UUID) : RecoveryResult

    /** The pointer referenced a ride that no longer exists; it was cleared. */
    data object Discarded : RecoveryResult
    data class InvalidState(val current: TrackingStatus) : RecoveryResult
}

package com.velo.core.bluetooth

/** Exponential backoff for reconnect attempts: 1 s, 2 s, 4 s ... capped at [maxDelayMillis]. Retries never stop. */
data class ReconnectPolicy(
    val initialDelayMillis: Long = 1_000,
    val maxDelayMillis: Long = 30_000,
    /** A connection attempt that has not completed after this long is abandoned and retried. */
    val connectTimeoutMillis: Long = 15_000,
    /** Each GATT operation (discovery, read, descriptor write) must complete within this. */
    val operationTimeoutMillis: Long = 10_000,
) {
    init {
        require(initialDelayMillis > 0 && maxDelayMillis >= initialDelayMillis) { "invalid delays" }
    }

    /** Delay before attempt number [attempt] (1-based). */
    fun delayMillis(attempt: Int): Long {
        if (attempt <= 1) return initialDelayMillis
        val shift = (attempt - 1).coerceAtMost(30)
        val delay = initialDelayMillis shl shift
        return if (delay <= 0 || delay > maxDelayMillis) maxDelayMillis else delay
    }
}

package com.velo.core.bluetooth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

sealed interface GattResult {
    data class Success(val value: ByteArray? = null) : GattResult {
        override fun equals(other: Any?) = other is Success && value.contentEquals(other.value)
        override fun hashCode() = value?.contentHashCode() ?: 0
    }

    data class Failure(val reason: String) : GattResult
}

/**
 * Android's GATT client allows only one outstanding operation per connection: starting a second
 * before the first's callback arrives silently fails. This queue runs operations strictly one at a
 * time: [execute] starts an operation and suspends until the matching callback calls [complete],
 * the operation times out, or the link drops ([failPending]).
 *
 * Callbacks arrive on a Binder thread; [complete] and [failPending] are thread safe.
 */
class GattOperationQueue(private val timeoutMillis: Long) {
    private val mutex = Mutex()

    @Volatile
    private var pending: CompletableDeferred<GattResult>? = null

    @Volatile
    private var closedReason: String? = null

    /** Runs [start] (which must return false if Android refused to start the operation) and awaits its callback. */
    suspend fun execute(name: String, start: () -> Boolean): GattResult = mutex.withLock {
        closedReason?.let { return GattResult.Failure("$name: $it") }
        val deferred = CompletableDeferred<GattResult>()
        pending = deferred
        try {
            val started = try {
                start()
            } catch (e: SecurityException) {
                return GattResult.Failure("$name: permission missing (${e.message})")
            }
            if (!started) return GattResult.Failure("$name could not be started")
            withTimeoutOrNull(timeoutMillis) { deferred.await() } ?: GattResult.Failure("$name timed out")
        } finally {
            pending = null
        }
    }

    /** Completes the operation in flight (no-op if none, e.g. a late callback after a timeout). */
    fun complete(result: GattResult) {
        pending?.complete(result)
    }

    /** The link is gone: fails the operation in flight and every later one. */
    fun failPending(reason: String) {
        closedReason = reason
        pending?.complete(GattResult.Failure(reason))
    }
}

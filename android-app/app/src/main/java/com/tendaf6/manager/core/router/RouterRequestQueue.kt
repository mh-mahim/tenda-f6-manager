package com.tendaf6.manager.core.router

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Single-lane sequential HTTP request gate for budget Tenda F6 GoAhead server.
 * Guarantees only 1 request is in flight at a time with >= minGapMs spacing.
 */
class RouterRequestQueue(
    private val minGapMs: Long = TendaConstants.MIN_REQUEST_GAP_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val mutex = Mutex()
    private var lastRequestFinishedAtMs: Long = 0L

    suspend fun <T> execute(block: suspend () -> T): T {
        return mutex.withLock {
            val now = clock()
            val elapsed = now - lastRequestFinishedAtMs
            if (lastRequestFinishedAtMs > 0L && elapsed < minGapMs) {
                delay(minGapMs - elapsed)
            }
            try {
                block()
            } finally {
                lastRequestFinishedAtMs = clock()
            }
        }
    }
}

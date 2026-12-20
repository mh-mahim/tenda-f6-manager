package com.tendaf6.manager.core.router

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BreakerState(
    val consecutiveFailures: Int = 0,
    val openUntilEpochMs: Long = 0L,
    val lastReason: String? = null,
) {
    fun isOpen(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs < openUntilEpochMs
    fun remainingSeconds(nowMs: Long = System.currentTimeMillis()): Long =
        ((openUntilEpochMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
}

/**
 * Prevents hammering the budget Tenda F6 router when it slows down or stops responding.
 * After 2 consecutive failures: backs off 15s -> 60s -> 300s (5m).
 */
class RouterSafetyBreaker(
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(BreakerState())
    val state: StateFlow<BreakerState> = _state.asStateFlow()

    fun checkAllowed(isUserInitiated: Boolean = false) {
        if (isUserInitiated) return
        val current = _state.value
        val now = clock()
        if (current.isOpen(now)) {
            val sec = current.remainingSeconds(now)
            throw RouterError.BusyBackoff(
                retryAfterSeconds = sec,
                msg = "Router is busy. Auto-polling paused for ${sec}s to keep it responsive.",
            )
        }
    }

    fun recordSuccess() {
        if (_state.value.consecutiveFailures != 0 || _state.value.openUntilEpochMs != 0L) {
            _state.value = BreakerState()
        }
    }

    fun recordTimeoutFailure(reason: String) {
        val nextCount = _state.value.consecutiveFailures + 1
        val backoffMs = when {
            nextCount < 2 -> 0L
            nextCount == 2 -> 15_000L
            nextCount == 3 -> 60_000L
            else -> 300_000L
        }
        val openUntil = if (backoffMs > 0L) clock() + backoffMs else 0L
        _state.value = BreakerState(
            consecutiveFailures = nextCount,
            openUntilEpochMs = openUntil,
            lastReason = reason,
        )
    }

    fun reset() {
        _state.value = BreakerState()
    }
}

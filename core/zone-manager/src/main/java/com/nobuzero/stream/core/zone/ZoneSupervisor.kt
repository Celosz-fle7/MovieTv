package com.nobuzero.stream.core.zone

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-zone coroutine supervisor & fault isolator.
 * Guarantees:
 * 1) Each ZoneId owns at most one active job (cancels stale requests on rapid remote navigation).
 * 2) Exceptions or timeouts inside one zone are caught and mapped to ZoneLoadState.Error
 *    without ever crashing the app or disturbing sibling zones.
 */
class ZoneSupervisor(
    private val scope: CoroutineScope,
    private val zoneManager: ZoneManager
) {
    private val activeJobs = ConcurrentHashMap<ZoneId, Job>()

    fun launchZone(
        zoneId: ZoneId,
        staggerDelayMs: Long = 0L,
        timeoutMs: Long = 15_000L,
        onLoading: () -> Unit = {},
        onSuccess: suspend () -> Unit,
        onError: (String) -> Unit
    ) {
        activeJobs[zoneId]?.cancel()
        zoneManager.setLifecycle(zoneId, ZoneLifecycle.VISIBLE)
        zoneManager.setLoadState(zoneId, ZoneLoadState.Loading)
        onLoading()

        val job = scope.launch {
            try {
                if (staggerDelayMs > 0L) delay(staggerDelayMs)
                withTimeout(timeoutMs) {
                    onSuccess()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = sanitizeError(t)
                zoneManager.setLoadState(zoneId, ZoneLoadState.Error(msg, recoverable = true))
                onError(msg)
            }
        }
        activeJobs[zoneId] = job
    }

    fun cancelZone(zoneId: ZoneId) {
        activeJobs.remove(zoneId)?.cancel()
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }

    private fun sanitizeError(t: Throwable): String {
        val raw = t.message?.trim().orEmpty()
        if (raw.isEmpty() || raw.contains("<html", ignoreCase = true) || raw.length > 160) {
            return "Unable to load this section. Please retry."
        }
        return raw
    }
}

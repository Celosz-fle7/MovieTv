package com.nobuzero.stream.core.cache

import android.util.LruCache
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded in-memory cache with per-zone namespaces, TTL expiration, stale-while-revalidate support,
 * and single-flight request deduplication to prevent thundering-herd spikes at 5M-user scale.
 */
class NamespacedMemoryCache(
    maxEntries: Int = 256,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class CacheEntry(
        val value: Any,
        val expiresAtMs: Long
    )

    data class FetchResult<T>(
        val value: T,
        val fromCache: Boolean,
        val stale: Boolean = false
    )

    private val cache = object : LruCache<String, CacheEntry>(maxEntries.coerceAtLeast(1)) {}
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()

    fun put(namespace: String, key: String, value: Any, ttlMs: Long = DEFAULT_TTL_MS) {
        val safeTtl = ttlMs.coerceAtLeast(1_000L)
        cache.put(compositeKey(namespace, key), CacheEntry(value, clockMs() + safeTtl))
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getFresh(namespace: String, key: String): T? {
        val entry = cache.get(compositeKey(namespace, key)) ?: return null
        return if (clockMs() <= entry.expiresAtMs) entry.value as? T else null
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> getStale(namespace: String, key: String): T? {
        return cache.get(compositeKey(namespace, key))?.value as? T
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(namespace: String, key: String): T? = getFresh(namespace, key)

    /**
     * Single-flight fetch per namespace+key: concurrent callers share one upstream request,
     * and stale cached data is returned automatically if upstream fails during server congestion.
     */
    suspend fun <T : Any> getOrFetch(
        namespace: String,
        key: String,
        ttlMs: Long = DEFAULT_TTL_MS,
        forceRefresh: Boolean = false,
        fetcher: suspend () -> T
    ): FetchResult<T> {
        if (!forceRefresh) {
            getFresh<T>(namespace, key)?.let { return FetchResult(it, fromCache = true, stale = false) }
        }
        val fullKey = compositeKey(namespace, key)
        val lock = inFlightLocks[fullKey] ?: run {
            val newLock = Mutex()
            inFlightLocks.putIfAbsent(fullKey, newLock) ?: newLock
        }
        return lock.withLock {
            if (!forceRefresh) {
                getFresh<T>(namespace, key)?.let { return@withLock FetchResult(it, fromCache = true, stale = false) }
            }
            try {
                val fresh = fetcher()
                put(namespace, key, fresh, ttlMs)
                FetchResult(fresh, fromCache = false, stale = false)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val stale = getStale<T>(namespace, key)
                if (stale != null) {
                    FetchResult(stale, fromCache = true, stale = true)
                } else {
                    throw t
                }
            }
        }
    }

    fun invalidate(namespace: String) {
        val prefix = "$namespace::"
        val keys = cache.snapshot().keys.filter { it.startsWith(prefix) }
        keys.forEach(cache::remove)
    }

    fun clear() = cache.evictAll()

    private fun compositeKey(namespace: String, key: String): String = "$namespace::$key"

    companion object {
        const val DEFAULT_TTL_MS: Long = 120_000L
    }
}

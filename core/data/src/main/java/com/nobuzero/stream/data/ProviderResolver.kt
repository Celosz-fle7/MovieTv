package com.nobuzero.stream.data

import com.nobuzero.stream.core.api.ProviderHealth
import com.nobuzero.stream.core.api.ProviderHttpException
import com.nobuzero.stream.core.cache.NamespacedMemoryCache
import com.nobuzero.stream.domain.*
import com.nobuzero.stream.nativebridge.NativeHttpStatusException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Resilient multi-provider executor with per-provider Circuit Breaker, HTTP status classification,
 * auth-refresh hook, and per-zone single-flight caching.
 */
class ProviderResolver(
    private val remoteConfig: RemoteConfigDataSource,
    private val factory: (ProviderConfig, EndpointConfig) -> StreamingProvider,
    private val authSession: AuthSessionProvider? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val failureThreshold: Int = 3,
    private val cooldownMs: Long = 30_000L
) {
    private val mutex = Mutex()
    @Volatile private var providers: List<StreamingProvider> = emptyList()
    @Volatile private var cacheTtlMs: Long = NamespacedMemoryCache.DEFAULT_TTL_MS
    private val healthMap = ConcurrentHashMap<String, ProviderHealth>()

    fun defaultCacheTtlMs(): Long = cacheTtlMs

    fun providerHealthSnapshot(): Map<String, ProviderHealth> = healthMap.toMap()

    private suspend fun refresh(): List<StreamingProvider> = mutex.withLock {
        if (providers.isNotEmpty()) return@withLock providers
        val config = remoteConfig.load()
        if (config.maintenanceMode) {
            throw IllegalStateException(config.maintenanceMessage ?: "Service is temporarily under maintenance")
        }
        cacheTtlMs = config.defaultCacheTtlSeconds * 1_000L
        val enabled = config.providers.filter { it.enabled }
        val ordered = enabled.sortedWith(
            compareBy<ProviderConfig> { if (it.id == config.activeProviderId) 0 else 1 }
                .thenBy { it.priority }
        )
        providers = ordered.map { factory(it, config.endpoints) }
        providers
    }

    suspend fun <T> execute(block: suspend (StreamingProvider) -> T): T {
        val candidates = refresh()
        if (candidates.isEmpty()) throw IllegalStateException("No enabled streaming providers configured")

        val now = clockMs()
        val eligible = candidates.filter { p ->
            val h = healthMap[p.providerId]
            h == null || h.available || now >= h.cooldownUntilEpochMs
        }.ifEmpty { candidates } // Half-open probe if every provider is in cooldown

        var last: Throwable? = null
        for (provider in eligible) {
            try {
                val value = block(provider)
                markSuccess(provider.providerId)
                return value
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val classified = classifyError(t)
                if (classified is ProviderHttpException) {
                    if (classified.isAuthError && authSession != null && authSession.onUnauthorized()) {
                        // Retry once with refreshed session token on the same provider
                        try {
                            val retried = block(provider)
                            markSuccess(provider.providerId)
                            return retried
                        } catch (retryErr: Throwable) {
                            if (retryErr is kotlinx.coroutines.CancellationException) throw retryErr
                            last = retryErr
                            continue
                        }
                    }
                    if (classified.isClientError) {
                        // Do not failover on 400/404 client errors (prevents N-x traffic amplification at 5M scale)
                        throw classified
                    }
                }
                markFailure(provider.providerId, classified)
                last = classified
            }
        }
        throw IllegalStateException("All configured streaming providers failed", last)
    }

    private fun classifyError(t: Throwable): Throwable = when (t) {
        is ProviderHttpException -> t
        is NativeHttpStatusException -> ProviderHttpException(t.statusCode, "HTTP ${t.statusCode}", t)
        else -> t
    }

    private fun markSuccess(providerId: String) {
        healthMap[providerId] = ProviderHealth(providerId, available = true, consecutiveFailures = 0)
    }

    private fun markFailure(providerId: String, error: Throwable) {
        val prev = healthMap[providerId]
        val failures = (prev?.consecutiveFailures ?: 0) + 1
        val openCircuit = failures >= failureThreshold
        healthMap[providerId] = ProviderHealth(
            providerId = providerId,
            available = !openCircuit,
            consecutiveFailures = failures,
            cooldownUntilEpochMs = if (openCircuit) clockMs() + cooldownMs else 0L,
            message = error.message
        )
    }

    suspend fun forceRefresh() = mutex.withLock {
        remoteConfig.load(force = true)
        providers = emptyList()
        healthMap.clear()
    }
}

/**
 * Zone-isolated repository implementation backed by ProviderResolver + NamespacedMemoryCache.
 * Each micro-zone (hero, trending, popular, category tabs, detail) caches and fails independently.
 */
class StreamingRepositoryImpl(
    private val resolver: ProviderResolver,
    private val cache: NamespacedMemoryCache = NamespacedMemoryCache()
) : StreamingRepository {

    override suspend fun getHome(): HomeContent =
        cache.getOrFetch("zone.home", "root", ttlMs = resolver.defaultCacheTtlMs()) {
            resolver.execute { it.getHome() }
        }.value

    override suspend fun getHero(): Media? =
        cache.getOrFetch("zone.hero", "featured", ttlMs = resolver.defaultCacheTtlMs()) {
            resolver.execute { it.getHero() } ?: MediaPlaceholderSentinel
        }.value.let { if (it === MediaPlaceholderSentinel) null else it as Media }

    override suspend fun getTrending(): List<Media> =
        cache.getOrFetch("zone.trending", "list", ttlMs = resolver.defaultCacheTtlMs()) {
            resolver.execute { it.getTrending() }
        }.value

    override suspend fun getPopular(): List<Media> =
        cache.getOrFetch("zone.popular", "list", ttlMs = resolver.defaultCacheTtlMs()) {
            resolver.execute { it.getPopular() }
        }.value

    override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
        cache.getOrFetch(
            namespace = "zone.catalog.${category.name.lowercase()}",
            key = cursor ?: "page_0",
            ttlMs = resolver.defaultCacheTtlMs()
        ) {
            resolver.execute { it.getCatalog(category, cursor) }
        }.value

    override suspend fun search(query: String, cursor: String?): PagedResult<Media> =
        cache.getOrFetch(
            namespace = "zone.search",
            key = "${query.trim().lowercase()}::${cursor ?: "page_0"}",
            ttlMs = 30_000L
        ) {
            resolver.execute { it.search(query, cursor) }
        }.value

    override suspend fun getDetail(id: String): MediaDetail =
        cache.getOrFetch("zone.detail", id, ttlMs = resolver.defaultCacheTtlMs()) {
            resolver.execute { it.getDetail(id) }
        }.value

    // Streams are never cached long-term because signed CDN URLs expire.
    override suspend fun getStream(id: String, episodeId: String?): StreamSource =
        resolver.execute { it.resolveStream(id, episodeId) }

    private object MediaPlaceholderSentinel
}

package com.nobuzero.stream

import android.content.Context
import com.nobuzero.stream.core.back.BackManager
import com.nobuzero.stream.core.cache.NamespacedMemoryCache
import com.nobuzero.stream.core.decoder.DecoderCapabilityManager
import com.nobuzero.stream.core.focus.ZoneFocusManager
import com.nobuzero.stream.core.zone.ZoneManager
import com.nobuzero.stream.data.LocalFrontendRepository
import com.nobuzero.stream.data.LocalProfileAndSettingsStore
import com.nobuzero.stream.data.ProviderResolver
import com.nobuzero.stream.data.RemoteConfigDataSource
import com.nobuzero.stream.data.RestProvider
import com.nobuzero.stream.data.StreamingRepositoryImpl
import com.nobuzero.stream.data.newtv.NewTvProvider
import com.nobuzero.stream.domain.AppPreferencesRepository
import com.nobuzero.stream.domain.AuthSessionProvider
import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.PagedResult
import com.nobuzero.stream.domain.ProfileRepository
import com.nobuzero.stream.domain.StreamSource
import com.nobuzero.stream.domain.StreamingRepository
import com.nobuzero.stream.domain.UserLibraryRepository
import com.nobuzero.stream.nativebridge.NativeHttpClient
import com.nobuzero.stream.nativebridge.NativeStreamInspector
import com.nobuzero.stream.player.PlayerController

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val configPrefs = appContext.getSharedPreferences("nobuzero_remote_config", Context.MODE_PRIVATE)

    val zoneManager = ZoneManager()
    val focusManager = ZoneFocusManager()
    val backManager = BackManager()
    val memoryCache = NamespacedMemoryCache(maxEntries = 512)
    val decoderCapabilityManager = DecoderCapabilityManager()
    val streamInspector = NativeStreamInspector()
    val httpClient = NativeHttpClient(allowEmulatorHttp = BuildConfig.DEBUG)
    val authSessionProvider: AuthSessionProvider = object : AuthSessionProvider {}

    val localRepository = LocalFrontendRepository(appContext)
    val profileAndSettingsStore = LocalProfileAndSettingsStore(appContext)
    val newTvProvider = NewTvProvider()

    val profileRepository: ProfileRepository = profileAndSettingsStore
    val appPreferencesRepository: AppPreferencesRepository = profileAndSettingsStore

    val streamingRepository: StreamingRepository = if (BuildConfig.REMOTE_CONFIG_URL.isNotBlank()) {
        val remoteConfig = RemoteConfigDataSource(
            http = httpClient,
            configUrl = BuildConfig.REMOTE_CONFIG_URL,
            prefs = configPrefs
        )
        val resolver = ProviderResolver(
            remoteConfig = remoteConfig,
            factory = { cfg, endpoints ->
                when (cfg.id.lowercase()) {
                    "newtv" -> newTvProvider
                    else -> RestProvider(
                        config = cfg,
                        http = httpClient,
                        endpoints = endpoints,
                        authSession = authSessionProvider
                    )
                }
            },
            authSession = authSessionProvider
        )
        StreamingRepositoryImpl(resolver = resolver, cache = memoryCache)
    } else {
        object : StreamingRepository {
            override suspend fun getHome(): HomeContent =
                memoryCache.getOrFetch("zone.home", newTvProvider.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    newTvProvider.getHome()
                }.value

            override suspend fun getHero(): Media? =
                getHome().featured

            override suspend fun getHeroCarousel(): List<Media> =
                memoryCache.getOrFetch("zone.hero", newTvProvider.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    newTvProvider.getHeroCarousel()
                }.value

            override suspend fun getTrending(): List<Media> =
                memoryCache.getOrFetch("zone.trending", newTvProvider.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    newTvProvider.getTrending()
                }.value

            override suspend fun getPopular(): List<Media> =
                memoryCache.getOrFetch("zone.popular", newTvProvider.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    newTvProvider.getPopular()
                }.value

            override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> =
                memoryCache.getOrFetch(
                    "zone.catalog.${newTvProvider.providerId}.${category.name.lowercase()}",
                    cursor ?: "default",
                    ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS
                ) {
                    newTvProvider.getCatalog(category, cursor)
                }.value

            override suspend fun search(query: String, cursor: String?): PagedResult<Media> =
                memoryCache.getOrFetch(
                    "zone.search.${newTvProvider.providerId}",
                    "${query.trim().lowercase()}::${cursor ?: "page_1"}",
                    ttlMs = 30_000L
                ) {
                    newTvProvider.search(query, cursor)
                }.value

            override suspend fun getDetail(id: String): MediaDetail =
                memoryCache.getOrFetch("zone.detail.${newTvProvider.providerId}", id, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    newTvProvider.getDetail(id)
                }.value

            override suspend fun getStream(id: String, episodeId: String?): StreamSource =
                newTvProvider.resolveStream(id, episodeId)
        }
    }

    val userLibraryRepository: UserLibraryRepository = localRepository

    val playerController = PlayerController(
        context = appContext,
        streamInspector = streamInspector,
        decoderCapabilityManager = decoderCapabilityManager
    )
}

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
import com.nobuzero.stream.data.VidsrcBuzzStreamResolver
import com.nobuzero.stream.data.WebViewStreamExtractor
import com.nobuzero.stream.data.flixvision.FlixVisionProvider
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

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
    val webViewStreamExtractor = WebViewStreamExtractor(appContext)
    val vidsrcBuzzStreamResolver = VidsrcBuzzStreamResolver()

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
                    "flixvision" -> FlixVisionProvider()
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
        val flixVisionProvider = FlixVisionProvider()
        fun activeProvider() = flixVisionProvider

        object : StreamingRepository {
            override suspend fun getHome(): HomeContent {
                val p = activeProvider()
                return memoryCache.getOrFetch("zone.home", p.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    p.getHome()
                }.value
            }

            override suspend fun getHero(): Media? =
                getHome().featured

            override suspend fun getTrending(): List<Media> {
                val p = activeProvider()
                return memoryCache.getOrFetch("zone.trending", p.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    p.getTrending()
                }.value
            }

            override suspend fun getPopular(): List<Media> {
                val p = activeProvider()
                return memoryCache.getOrFetch("zone.popular", p.providerId, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    p.getPopular()
                }.value
            }

            override suspend fun getCatalog(category: CatalogCategory, cursor: String?): PagedResult<Media> {
                val p = activeProvider()
                return memoryCache.getOrFetch(
                    "zone.catalog.${p.providerId}.${category.name.lowercase()}",
                    cursor ?: "page_1",
                    ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS
                ) {
                    p.getCatalog(category, cursor)
                }.value
            }

            override suspend fun search(query: String, cursor: String?): PagedResult<Media> {
                val p = activeProvider()
                return memoryCache.getOrFetch(
                    "zone.search.${p.providerId}",
                    "${query.trim().lowercase()}::${cursor ?: "page_1"}",
                    ttlMs = 30_000L
                ) {
                    p.search(query, cursor)
                }.value
            }

            override suspend fun getDetail(id: String): MediaDetail {
                val p = activeProvider()
                return memoryCache.getOrFetch("zone.detail.${p.providerId}", id, ttlMs = NamespacedMemoryCache.DEFAULT_TTL_MS) {
                    p.getDetail(id)
                }.value
            }

            override suspend fun getStream(id: String, episodeId: String?): StreamSource = coroutineScope {
                val initialDeferred = async { activeProvider().resolveStream(id, episodeId) }
                val direct = vidsrcBuzzStreamResolver.resolve(id, episodeId)
                val initial = initialDeferred.await()

                if (direct != null) {
                    return@coroutineScope initial.copy(
                        url = direct.url,
                        mimeType = direct.mimeType ?: initial.mimeType,
                        headers = initial.headers + direct.headers,
                        backupUrls = direct.backupUrls
                    )
                }

                val extracted = webViewStreamExtractor.extractFromCandidates(initial.allCandidateUrls())
                    ?: throw IllegalStateException("Tidak ada stream video valid yang bisa diputar dari server saat ini.")
                initial.copy(
                    url = extracted.url,
                    mimeType = extracted.mimeType ?: initial.mimeType,
                    headers = initial.headers + extracted.headers,
                    backupUrls = emptyList()
                )
            }
        }
    }

    val userLibraryRepository: UserLibraryRepository = localRepository

    val playerController = PlayerController(
        context = appContext,
        streamInspector = streamInspector,
        decoderCapabilityManager = decoderCapabilityManager
    )
}

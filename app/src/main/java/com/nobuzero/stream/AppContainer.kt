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
import com.nobuzero.stream.domain.AppPreferencesRepository
import com.nobuzero.stream.domain.AuthSessionProvider
import com.nobuzero.stream.domain.ProfileRepository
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
                RestProvider(
                    config = cfg,
                    http = httpClient,
                    endpoints = endpoints,
                    authSession = authSessionProvider
                )
            },
            authSession = authSessionProvider
        )
        StreamingRepositoryImpl(resolver = resolver, cache = memoryCache)
    } else {
        localRepository
    }

    val userLibraryRepository: UserLibraryRepository = localRepository

    val playerController = PlayerController(
        context = appContext,
        streamInspector = streamInspector,
        decoderCapabilityManager = decoderCapabilityManager
    )
}

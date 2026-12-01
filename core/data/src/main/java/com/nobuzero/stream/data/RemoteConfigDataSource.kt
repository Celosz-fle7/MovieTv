package com.nobuzero.stream.data

import android.content.SharedPreferences
import com.nobuzero.stream.nativebridge.NativeHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Fetches remote provider configuration with disk-backed last-known-good fallback
 * so cold starts survive transient config-server congestion.
 */
class RemoteConfigDataSource(
    private val http: NativeHttpClient,
    private val configUrl: String,
    private val prefs: SharedPreferences? = null
) {
    @Volatile
    private var cached: RemoteApiConfig? = null

    suspend fun load(force: Boolean = false): RemoteApiConfig = withContext(Dispatchers.IO) {
        if (!force) cached?.let { return@withContext it }
        val downloaded = runCatching {
            val raw = http.get(configUrl)
            val parsed = RemoteApiConfig.parse(raw)
            prefs?.edit()?.putString(KEY_LAST_CONFIG, raw)?.apply()
            parsed
        }
        val config = downloaded.getOrElse { networkError ->
            cached ?: loadPersistedConfig()
            ?: throw IllegalStateException("Remote API configuration unavailable", networkError)
        }
        cached = config
        config
    }

    private fun loadPersistedConfig(): RemoteApiConfig? {
        val raw = prefs?.getString(KEY_LAST_CONFIG, null)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { RemoteApiConfig.parse(raw) }.getOrNull()
    }

    fun currentEndpoints(): EndpointConfig = cached?.endpoints ?: EndpointConfig()

    companion object {
        private const val KEY_LAST_CONFIG = "nobuzero_last_known_remote_config"
    }
}

package com.nobuzero.stream.data

import org.json.JSONObject

data class ProviderConfig(
    val id: String,
    val baseUrl: String,
    val apiKey: String?,
    val enabled: Boolean,
    val priority: Int,
    val headers: Map<String, String> = emptyMap()
)

data class EndpointConfig(
    val home: String = "v1/home",
    val hero: String = "v1/hero",
    val trending: String = "v1/trending",
    val popular: String = "v1/popular",
    val discover: String = "v1/catalog/discover?cursor={cursor}",
    val movies: String = "v1/catalog/movies?cursor={cursor}",
    val series: String = "v1/catalog/series?cursor={cursor}",
    val search: String = "v1/search?q={query}&cursor={cursor}",
    val detail: String = "v1/media/{id}",
    val stream: String = "v1/media/{id}/stream"
)

data class RemoteApiConfig(
    val providers: List<ProviderConfig>,
    val activeProviderId: String,
    val endpoints: EndpointConfig,
    val minAppVersionCode: Int = 1,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String? = null,
    val defaultCacheTtlSeconds: Long = 120L
) {
    companion object {
        fun parse(raw: String): RemoteApiConfig {
            val root = JSONObject(raw)
            val providerArray = root.getJSONArray("providers")
            val providers = (0 until providerArray.length()).map { index ->
                val p = providerArray.getJSONObject(index)
                val headersObj = p.optJSONObject("headers")
                val headers = if (headersObj != null) {
                    headersObj.keys().asSequence().associateWith { headersObj.optString(it) }
                } else emptyMap()
                ProviderConfig(
                    id = p.getString("id"),
                    baseUrl = p.getString("baseUrl").trimEnd('/') + "/",
                    apiKey = p.optString("apiKey").takeIf { it.isNotBlank() },
                    enabled = p.optBoolean("enabled", true),
                    priority = p.optInt("priority", 100),
                    headers = headers
                )
            }
            val e = root.optJSONObject("endpoints") ?: JSONObject()
            return RemoteApiConfig(
                providers = providers,
                activeProviderId = root.optString("activeProviderId"),
                endpoints = EndpointConfig(
                    home = e.optString("home", "v1/home"),
                    hero = e.optString("hero", "v1/hero"),
                    trending = e.optString("trending", "v1/trending"),
                    popular = e.optString("popular", "v1/popular"),
                    discover = e.optString("discover", "v1/catalog/discover?cursor={cursor}"),
                    movies = e.optString("movies", "v1/catalog/movies?cursor={cursor}"),
                    series = e.optString("series", "v1/catalog/series?cursor={cursor}"),
                    search = e.optString("search", "v1/search?q={query}&cursor={cursor}"),
                    detail = e.optString("detail", "v1/media/{id}"),
                    stream = e.optString("stream", "v1/media/{id}/stream")
                ),
                minAppVersionCode = root.optInt("minAppVersionCode", 1),
                maintenanceMode = root.optBoolean("maintenanceMode", false),
                maintenanceMessage = root.optString("maintenanceMessage").takeIf { it.isNotBlank() },
                defaultCacheTtlSeconds = root.optLong("defaultCacheTtlSeconds", 120L).coerceAtLeast(15L)
            )
        }
    }
}

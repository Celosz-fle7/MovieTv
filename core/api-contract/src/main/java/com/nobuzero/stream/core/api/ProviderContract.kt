package com.nobuzero.stream.core.api

import com.nobuzero.stream.domain.CatalogCategory
import com.nobuzero.stream.domain.HomeContent
import com.nobuzero.stream.domain.Media
import com.nobuzero.stream.domain.MediaDetail
import com.nobuzero.stream.domain.PagedResult
import com.nobuzero.stream.domain.StreamSource

/**
 * Single canonical provider boundary.
 * All future cloning-provider adapters implement CatalogProvider inside :core:data;
 * ViewModels and Compose screens never see provider DTOs.
 */
interface CatalogProvider {
    val providerId: String
    suspend fun getHome(): HomeContent
    suspend fun getHero(): Media? = getHome().featured
    suspend fun getTrending(): List<Media> = getHome().trending
    suspend fun getPopular(): List<Media> = getHome().popular
    suspend fun getCatalog(category: CatalogCategory, cursor: String? = null): PagedResult<Media>
    suspend fun search(query: String, cursor: String? = null): PagedResult<Media>
    suspend fun getDetail(mediaId: String): MediaDetail
    suspend fun resolveStream(mediaId: String, episodeId: String? = null): StreamSource
}

data class ProviderHealth(
    val providerId: String,
    val available: Boolean,
    val consecutiveFailures: Int = 0,
    val cooldownUntilEpochMs: Long = 0L,
    val message: String? = null
)

class ProviderHttpException(
    val statusCode: Int,
    override val message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    val isAuthError: Boolean get() = statusCode == 401 || statusCode == 403
    val isClientError: Boolean get() = statusCode in 400..499 && statusCode != 408 && statusCode != 429
    val isRetryable: Boolean get() = statusCode == 408 || statusCode == 429 || statusCode >= 500
}

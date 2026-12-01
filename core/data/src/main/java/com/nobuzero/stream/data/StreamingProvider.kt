package com.nobuzero.stream.data

import com.nobuzero.stream.core.api.CatalogProvider

/**
 * Unified provider interface backed by :core:api-contract's CatalogProvider.
 * Add a new adapter implementing StreamingProvider for any cloning API contract.
 */
interface StreamingProvider : CatalogProvider {
    val id: String get() = providerId
}

interface ProviderFactory {
    fun create(config: ProviderConfig, endpoints: EndpointConfig): StreamingProvider
}

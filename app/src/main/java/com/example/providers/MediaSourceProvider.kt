package com.example.providers

import com.example.models.ProviderCapability
import com.example.models.UrlAnalysisResult

interface MediaSourceProvider {
    val id: String
    val displayName: String

    fun getCapability(): ProviderCapability
    fun supportsUrl(url: String): Boolean
    suspend fun analyze(url: String): UrlAnalysisResult
}

class ProviderRegistry(
    private val providers: List<MediaSourceProvider>
) {
    fun getCapabilities(): List<ProviderCapability> = providers.map { it.getCapability() }

    fun findProviderForUrl(url: String): MediaSourceProvider? =
        providers.firstOrNull { it.getCapability().enabled && it.supportsUrl(url) }

    fun getDefaultDirectProvider(): MediaSourceProvider? =
        providers.firstOrNull { it.id == "direct_http" }
}

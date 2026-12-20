package com.example.providers

import com.example.models.AnalysisErrorType
import com.example.models.ProviderCapability
import com.example.models.UrlAnalysisResult

/**
 * Isolated slot for future authorized/official platform API integrations.
 * v1.0 does not bundle third-party API secrets or scrape protected services.
 */
class OfficialApiProvider : MediaSourceProvider {
    override val id: String = "official_api"
    override val displayName: String = "Official API Provider"

    override fun getCapability(): ProviderCapability = ProviderCapability(
        id = id,
        name = displayName,
        description = "Reserved for future official, authorized platform API integrations.",
        enabled = false,
        supportsDirectLinks = false,
        statusNote = "Not configured in v1.0"
    )

    override fun supportsUrl(url: String): Boolean = false

    override suspend fun analyze(url: String): UrlAnalysisResult {
        return UrlAnalysisResult.Error(
            originalUrl = url,
            errorType = AnalysisErrorType.UNSUPPORTED_WEBSITE,
            message = "Official API provider is not configured in v1.0. Use authorized direct media URLs."
        )
    }
}

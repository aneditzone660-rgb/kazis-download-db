package com.example.analyzer

import com.example.models.AnalysisErrorType
import com.example.models.UrlAnalysisResult
import com.example.providers.ProviderRegistry
import com.example.utils.FormatUtils

class UrlAnalyzerEngine(
    private val providerRegistry: ProviderRegistry,
    private val isNetworkConnected: () -> Boolean
) {
    suspend fun analyze(rawUrl: String): UrlAnalysisResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlAnalysisResult.Error(
                originalUrl = rawUrl,
                errorType = AnalysisErrorType.INVALID_URL,
                message = "Enter or paste a URL to analyze."
            )
        }

        if (!isNetworkConnected()) {
            return UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.NO_INTERNET,
                message = "No internet connection detected. Check Wi-Fi or mobile data."
            )
        }

        val provider = providerRegistry.findProviderForUrl(trimmed)
            ?: providerRegistry.getDefaultDirectProvider()

        if (provider == null) {
            return UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.UNSUPPORTED_WEBSITE,
                message = "No active provider supports this URL."
            )
        }

        if (!FormatUtils.isValidHttpUrl(trimmed)) {
            return UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.INVALID_URL,
                message = "Please enter a valid https:// or http:// URL."
            )
        }

        return provider.analyze(trimmed)
    }
}

package com.example.providers

import com.example.models.AnalysisErrorType
import com.example.models.ProviderCapability
import com.example.models.UrlAnalysisResult
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

data class BackendConfig(
    val baseUrl: String = "",
    val apiVersion: String = "v1",
    val timeoutSeconds: Long = 20L
)

/**
 * Centralized client prepared for a future private KazisMods backend.
 * Stores no permanent third-party secrets in APK files and does not emit fake responses.
 */
class BackendApiClient(
    private val httpClient: OkHttpClient
) {
    @Volatile
    private var config: BackendConfig = BackendConfig()

    @Volatile
    private var sessionToken: String? = null

    fun updateConfig(baseUrl: String, apiVersion: String) {
        val cleaned = baseUrl.trim().trimEnd('/')
        config = config.copy(
            baseUrl = if (cleaned.isNotEmpty() && FormatUtils.isHttpsUrl(cleaned)) cleaned else "",
            apiVersion = apiVersion.trim().ifBlank { "v1" }
        )
    }

    fun getConfig(): BackendConfig = config

    fun setSessionToken(token: String?) {
        sessionToken = token?.takeIf { it.isNotBlank() }
    }

    fun isConfigured(): Boolean = config.baseUrl.isNotBlank() && FormatUtils.isHttpsUrl(config.baseUrl)

    suspend fun fetchProviderConfiguration(): Result<String> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Private backend base URL is not configured."))
        }
        val endpoint = "${config.baseUrl}/api/${config.apiVersion}/providers/config"
        val requestBuilder = Request.Builder()
            .url(endpoint)
            .get()
            .header("Accept", "application/json")
            .header("X-App-Client", "KazisTube-Android/1.0.0")

        sessionToken?.let { token ->
            requestBuilder.header("Authorization", "Bearer $token")
        }

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                when {
                    response.code == 429 -> Result.failure(IOException("Rate limit exceeded (HTTP 429). Please try later."))
                    response.code == 401 -> Result.failure(IOException("Unauthorized (HTTP 401). Valid session token required."))
                    !response.isSuccessful -> Result.failure(IOException("Backend returned HTTP ${response.code}."))
                    else -> Result.success(response.body?.string().orEmpty())
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class FuturePrivateApiProvider(
    private val apiClient: BackendApiClient
) : MediaSourceProvider {
    override val id: String = "future_private_api"
    override val displayName: String = "Private Backend API"

    override fun getCapability(): ProviderCapability = ProviderCapability(
        id = id,
        name = displayName,
        description = "Architecture-ready client for a future private KazisMods HTTPS backend with token auth and API versioning.",
        enabled = false,
        supportsDirectLinks = false,
        statusNote = if (apiClient.isConfigured()) "Endpoint set (awaiting backend activation)" else "Standby • HTTPS backend URL empty"
    )

    override fun supportsUrl(url: String): Boolean = false

    override suspend fun analyze(url: String): UrlAnalysisResult {
        return UrlAnalysisResult.Error(
            originalUrl = url,
            errorType = AnalysisErrorType.UNSUPPORTED_WEBSITE,
            message = "Private backend provider is in standby for v1.0. Configure a live HTTPS backend when ready."
        )
    }
}

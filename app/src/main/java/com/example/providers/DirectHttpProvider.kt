package com.example.providers

import android.net.Uri
import com.example.models.AnalysisErrorType
import com.example.models.MediaFormatOption
import com.example.models.ProviderCapability
import com.example.models.UrlAnalysisResult
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

class DirectHttpProvider(
    private val okHttpClient: OkHttpClient
) : MediaSourceProvider {

    override val id: String = "direct_http"
    override val displayName: String = "Direct HTTP/HTTPS Engine"

    override fun getCapability(): ProviderCapability = ProviderCapability(
        id = id,
        name = displayName,
        description = "Analyzes and streams authorized direct media and file URLs (MP4, WebM, MP3, M4A, PDF, ZIP).",
        enabled = true,
        supportsDirectLinks = true,
        statusNote = "Active • No API key required"
    )

    override fun supportsUrl(url: String): Boolean = FormatUtils.isValidHttpUrl(url)

    override suspend fun analyze(url: String): UrlAnalysisResult = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) {
            return@withContext UrlAnalysisResult.Error(
                originalUrl = url,
                errorType = AnalysisErrorType.INVALID_URL,
                message = "Please enter a valid HTTP or HTTPS URL."
            )
        }

        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase(Locale.US)
        if (scheme == null || (scheme != "https" && scheme != "http")) {
            return@withContext UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.UNSUPPORTED_SCHEME,
                message = "Only http:// and https:// URLs are supported."
            )
        }

        if (!FormatUtils.isValidHttpUrl(trimmed)) {
            return@withContext UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.INVALID_URL,
                message = "The URL format appears invalid."
            )
        }

        if (scheme == "http") {
            return@withContext UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.CLEARTEXT_BLOCKED,
                message = "Plain HTTP is disabled for security. Please use an HTTPS URL."
            )
        }

        try {
            // Try HEAD first to avoid transferring payload bytes.
            val headRequest = Request.Builder()
                .url(trimmed)
                .head()
                .header("User-Agent", "KazisTube/1.0.0 (Android)")
                .build()

            var response = okHttpClient.newCall(headRequest).execute()
            var redirectCount = countPriorRedirects(response)

            // Some servers reject HEAD (405 / 403 / 501); fall back to minimal GET with Range: bytes=0-0.
            if (response.code == 405 || response.code == 403 || response.code == 501 || response.code == 400) {
                response.close()
                val rangeGet = Request.Builder()
                    .url(trimmed)
                    .get()
                    .header("Range", "bytes=0-0")
                    .header("User-Agent", "KazisTube/1.0.0 (Android)")
                    .build()
                response = okHttpClient.newCall(rangeGet).execute()
                redirectCount = countPriorRedirects(response)
            }

            response.use { res ->
                val statusCode = res.code
                val finalUrl = res.request.url.toString()

                if (statusCode == 404 || statusCode == 410) {
                    return@withContext UrlAnalysisResult.Error(
                        originalUrl = trimmed,
                        errorType = AnalysisErrorType.NOT_FOUND,
                        message = "Resource not found on the server (HTTP $statusCode).",
                        statusCode = statusCode
                    )
                }

                if (!res.isSuccessful && statusCode != 206) {
                    return@withContext UrlAnalysisResult.Error(
                        originalUrl = trimmed,
                        errorType = AnalysisErrorType.SERVER_ERROR,
                        message = "Server responded with HTTP $statusCode ${res.message}.",
                        statusCode = statusCode
                    )
                }

                val rawContentType = res.header("Content-Type")
                    ?.substringBefore(';')
                    ?.trim()
                    ?.lowercase(Locale.US)
                    .orEmpty()

                val dispositionName = FormatUtils.extractFileNameFromDisposition(res.header("Content-Disposition"))
                val urlPathName = res.request.url.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() }
                val candidateName = dispositionName ?: urlPathName ?: "download_${System.currentTimeMillis()}"

                val acceptRanges = res.header("Accept-Ranges")?.lowercase(Locale.US).orEmpty()
                val contentRange = res.header("Content-Range")
                val supportsResume = acceptRanges.contains("bytes") || statusCode == 206 ||
                    (!contentRange.isNullOrBlank() && contentRange.startsWith("bytes"))

                val contentLength = parseContentLength(res.header("Content-Length"), contentRange, statusCode)
                val ext = FormatUtils.guessExtension(rawContentType, candidateName)
                val effectiveMime = if (rawContentType.isNotBlank() && rawContentType != "application/octet-stream") {
                    rawContentType
                } else {
                    FormatUtils.guessMimeTypeFromFileName(candidateName)
                }
                val safeFileName = FormatUtils.sanitizeFileName(candidateName, ext)
                val category = FormatUtils.categorize(effectiveMime, ext)
                val isHtmlPage = rawContentType.contains("text/html") || rawContentType.contains("application/xhtml+xml")

                val formats = if (isHtmlPage) {
                    emptyList()
                } else {
                    listOf(
                        MediaFormatOption(
                            id = "original",
                            label = buildOriginalFormatLabel(ext, effectiveMime),
                            mimeType = effectiveMime,
                            extension = ext.ifBlank { "bin" },
                            sizeBytes = contentLength,
                            url = finalUrl,
                            supportsResume = supportsResume
                        )
                    )
                }

                UrlAnalysisResult.Success(
                    originalUrl = trimmed,
                    resolvedUrl = finalUrl,
                    redirectCount = redirectCount,
                    fileName = safeFileName,
                    mimeType = effectiveMime.ifBlank { "application/octet-stream" },
                    extension = ext,
                    contentLength = contentLength,
                    supportsResume = supportsResume,
                    providerName = displayName,
                    statusCode = statusCode,
                    category = category,
                    isHtmlPage = isHtmlPage,
                    formats = formats
                )
            }
        } catch (e: SocketTimeoutException) {
            UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.TIMEOUT,
                message = "Connection timed out. Please check the server or your internet speed."
            )
        } catch (e: UnknownHostException) {
            UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.NO_INTERNET,
                message = "Could not reach host. Verify your internet connection and URL."
            )
        } catch (e: SSLException) {
            UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.SSL_ERROR,
                message = "Secure SSL/TLS verification failed. KazisTube does not bypass certificate errors."
            )
        } catch (e: IOException) {
            UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.SERVER_ERROR,
                message = e.message ?: "Network error occurred while inspecting the URL."
            )
        } catch (e: Exception) {
            UrlAnalysisResult.Error(
                originalUrl = trimmed,
                errorType = AnalysisErrorType.UNKNOWN,
                message = e.message ?: "Unexpected error while analyzing URL."
            )
        }
    }

    private fun countPriorRedirects(response: okhttp3.Response): Int {
        var count = 0
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }

    private fun parseContentLength(lengthHeader: String?, rangeHeader: String?, statusCode: Int): Long {
        if (!rangeHeader.isNullOrBlank() && rangeHeader.contains('/')) {
            val totalStr = rangeHeader.substringAfter('/').trim()
            if (totalStr != "*") {
                totalStr.toLongOrNull()?.let { if (it >= 0) return it }
            }
        }
        if (statusCode == 206) return -1L
        return lengthHeader?.toLongOrNull()?.takeIf { it >= 0 } ?: -1L
    }

    private fun buildOriginalFormatLabel(ext: String, mimeType: String): String {
        val upperExt = ext.uppercase(Locale.US)
        return when {
            upperExt.isNotBlank() -> "Original ($upperExt)"
            mimeType.isNotBlank() -> "Original ($mimeType)"
            else -> "Original File"
        }
    }
}

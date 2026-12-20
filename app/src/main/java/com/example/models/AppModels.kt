package com.example.models

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class DownloadFilter {
    ALL,
    ACTIVE,
    COMPLETED,
    FAILED,
    CANCELLED
}

enum class FileCategory {
    ALL,
    VIDEO,
    AUDIO,
    DOCUMENT,
    OTHER
}

enum class FileSortMode {
    DATE_DESC,
    NAME_ASC,
    SIZE_DESC
}

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    BANGLA("bn", "বাংলা")
}

data class MediaFormatOption(
    val id: String,
    val label: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long,
    val url: String,
    val supportsResume: Boolean
)

sealed class UrlAnalysisResult {
    data class Success(
        val originalUrl: String,
        val resolvedUrl: String,
        val redirectCount: Int,
        val fileName: String,
        val mimeType: String,
        val extension: String,
        val contentLength: Long,
        val supportsResume: Boolean,
        val providerName: String,
        val statusCode: Int,
        val category: FileCategory,
        val isHtmlPage: Boolean,
        val formats: List<MediaFormatOption>
    ) : UrlAnalysisResult()

    data class Error(
        val originalUrl: String,
        val errorType: AnalysisErrorType,
        val message: String,
        val statusCode: Int? = null
    ) : UrlAnalysisResult()
}

enum class AnalysisErrorType {
    INVALID_URL,
    UNSUPPORTED_SCHEME,
    NO_INTERNET,
    TIMEOUT,
    SERVER_ERROR,
    NOT_FOUND,
    UNSUPPORTED_WEBSITE,
    CLEARTEXT_BLOCKED,
    SSL_ERROR,
    UNKNOWN
}

data class BrowserTabState(
    val id: String,
    val url: String,
    val title: String,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isDesktopMode: Boolean = false,
    val errorMessage: String? = null,
    val isSslError: Boolean = false
)

data class LocalFileItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val category: FileCategory,
    val sourceUrl: String? = null,
    val downloadId: Long? = null
)

data class StorageStats(
    val appDownloadsBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val fileCount: Int = 0,
    val videoBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val documentBytes: Long = 0L,
    val otherBytes: Long = 0L
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val maxConcurrentDownloads: Int = 3,
    val wifiOnly: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val autoRetry: Boolean = true,
    val exportToPublicDownloads: Boolean = false,
    val browserJavaScriptEnabled: Boolean = true,
    val browserSaveHistory: Boolean = true,
    val browserDesktopDefault: Boolean = false,
    val backendBaseUrl: String = "",
    val backendApiVersion: String = "v1"
)

data class ProviderCapability(
    val id: String,
    val name: String,
    val description: String,
    val enabled: Boolean,
    val supportsDirectLinks: Boolean,
    val statusNote: String
)

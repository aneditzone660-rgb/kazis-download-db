package com.example.database

import com.example.models.AppLanguage
import com.example.models.AppSettings
import com.example.models.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppRepository(private val db: KazisTubeDatabase) {
    private val downloadDao = db.downloadDao()
    private val historyDao = db.browserHistoryDao()
    private val bookmarkDao = db.bookmarkDao()
    private val prefDao = db.preferenceDao()
    private val queueMetaDao = db.queueMetaDao()

    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val history: Flow<List<BrowserHistoryEntity>> = historyDao.observeAll()
    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()

    val settings: Flow<AppSettings> = prefDao.observeAll().map { rows ->
        val map = rows.associate { it.key to it.value }
        AppSettings(
            themeMode = map[KEY_THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            language = map[KEY_LANGUAGE]?.let { code -> AppLanguage.entries.firstOrNull { it.code == code } } ?: AppLanguage.ENGLISH,
            maxConcurrentDownloads = map[KEY_MAX_CONCURRENT]?.toIntOrNull()?.coerceIn(1, 5) ?: 3,
            wifiOnly = map[KEY_WIFI_ONLY]?.toBooleanStrictOrNull() ?: false,
            notificationsEnabled = map[KEY_NOTIFICATIONS]?.toBooleanStrictOrNull() ?: true,
            autoRetry = map[KEY_AUTO_RETRY]?.toBooleanStrictOrNull() ?: true,
            exportToPublicDownloads = map[KEY_EXPORT_PUBLIC]?.toBooleanStrictOrNull() ?: false,
            browserJavaScriptEnabled = map[KEY_BROWSER_JS]?.toBooleanStrictOrNull() ?: true,
            browserSaveHistory = map[KEY_BROWSER_HISTORY]?.toBooleanStrictOrNull() ?: true,
            browserDesktopDefault = map[KEY_BROWSER_DESKTOP]?.toBooleanStrictOrNull() ?: false,
            backendBaseUrl = map[KEY_BACKEND_URL].orEmpty(),
            backendApiVersion = map[KEY_BACKEND_VERSION] ?: "v1"
        )
    }

    suspend fun insertDownload(entity: DownloadEntity): Long = downloadDao.insert(entity)
    suspend fun updateDownload(entity: DownloadEntity) = downloadDao.update(entity)
    suspend fun getDownloadById(id: Long): DownloadEntity? = downloadDao.getById(id)
    suspend fun findDuplicateByUrl(url: String): DownloadEntity? = downloadDao.findDuplicateByUrl(url)
    suspend fun getDownloadByFilePath(path: String): DownloadEntity? = downloadDao.getByFilePath(path)
    suspend fun getActiveOrQueued(): List<DownloadEntity> = downloadDao.getActiveOrQueued()
    suspend fun getDownloading(): List<DownloadEntity> = downloadDao.getDownloading()
    suspend fun updateDownloadStatus(id: Long, status: String, error: String? = null) =
        downloadDao.updateStatus(id, status, error)

    suspend fun updateDownloadProgress(
        id: Long,
        downloaded: Long,
        total: Long,
        speed: Long,
        eta: Long,
        supportsResume: Boolean,
        status: String
    ) = downloadDao.updateProgress(id, downloaded, total, speed, eta, supportsResume, status)

    suspend fun updateFileLocation(id: Long, newName: String, newPath: String) =
        downloadDao.updateFileLocation(id, newName, newPath)

    suspend fun resetInFlightDownloads() = downloadDao.resetInFlightDownloads()
    suspend fun deleteDownloadById(id: Long) {
        downloadDao.deleteById(id)
        queueMetaDao.delete(id)
    }

    suspend fun clearFinishedDownloads() = downloadDao.clearFinished()
    suspend fun clearAllDownloads() = downloadDao.clearAll()

    suspend fun upsertQueueMeta(meta: QueueMetaEntity) = queueMetaDao.upsert(meta)
    suspend fun getQueueMeta(downloadId: Long): QueueMetaEntity? = queueMetaDao.get(downloadId)

    suspend fun addHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        historyDao.insert(BrowserHistoryEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun deleteHistoryById(id: Long) = historyDao.deleteById(id)
    suspend fun clearHistory() = historyDao.clearAll()

    suspend fun toggleBookmark(title: String, url: String): Boolean {
        val existing = bookmarkDao.findByUrl(url)
        return if (existing != null) {
            bookmarkDao.deleteByUrl(url)
            false
        } else {
            bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
            true
        }
    }

    suspend fun deleteBookmarkById(id: Long) = bookmarkDao.deleteById(id)

    suspend fun setPreference(key: String, value: String) {
        prefDao.put(UserPreferenceEntity(key = key, value = value))
    }

    suspend fun getPreference(key: String): String? = prefDao.getValue(key)

    companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_LANGUAGE = "language"
        const val KEY_MAX_CONCURRENT = "max_concurrent_downloads"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_NOTIFICATIONS = "notifications_enabled"
        const val KEY_AUTO_RETRY = "auto_retry"
        const val KEY_EXPORT_PUBLIC = "export_public_downloads"
        const val KEY_BROWSER_JS = "browser_js_enabled"
        const val KEY_BROWSER_HISTORY = "browser_save_history"
        const val KEY_BROWSER_DESKTOP = "browser_desktop_default"
        const val KEY_BACKEND_URL = "backend_base_url"
        const val KEY_BACKEND_VERSION = "backend_api_version"
    }
}

package com.example.viewmodel

import android.app.Application
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KazisTubeApp
import com.example.database.AppRepository
import com.example.database.BookmarkEntity
import com.example.database.BrowserHistoryEntity
import com.example.database.DownloadEntity
import com.example.downloader.EnqueueRequest
import com.example.downloader.EnqueueResult
import com.example.models.AppLanguage
import com.example.models.AppSettings
import com.example.models.BrowserTabState
import com.example.models.DownloadFilter
import com.example.models.FileCategory
import com.example.models.FileSortMode
import com.example.models.LocalFileItem
import com.example.models.ProviderCapability
import com.example.models.StorageStats
import com.example.models.ThemeMode
import com.example.models.UrlAnalysisResult
import com.example.utils.FormatUtils
import com.example.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class AppTab { HOME, BROWSER, DOWNLOADS, FILES, SETTINGS }

sealed class AnalysisUiState {
    data object Idle : AnalysisUiState()
    data object Loading : AnalysisUiState()
    data class Done(val result: UrlAnalysisResult) : AnalysisUiState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as KazisTubeApp
    private val repository = app.repository
    private val analyzer = app.urlAnalyzer
    private val downloadEngine = app.downloadEngine
    private val storageManager = app.storageManager
    private val backendApiClient = app.backendApiClient

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _analysisState = MutableStateFlow<AnalysisUiState>(AnalysisUiState.Idle)
    val analysisState: StateFlow<AnalysisUiState> = _analysisState.asStateFlow()

    private val _duplicatePrompt = MutableStateFlow<Pair<EnqueueRequest, DownloadEntity>?>(null)
    val duplicatePrompt: StateFlow<Pair<EnqueueRequest, DownloadEntity>?> = _duplicatePrompt.asStateFlow()

    private val _downloadFilter = MutableStateFlow(DownloadFilter.ALL)
    val downloadFilter: StateFlow<DownloadFilter> = _downloadFilter.asStateFlow()

    private val _fileCategory = MutableStateFlow(FileCategory.ALL)
    val fileCategory: StateFlow<FileCategory> = _fileCategory.asStateFlow()

    private val _fileSort = MutableStateFlow(FileSortMode.DATE_DESC)
    val fileSort: StateFlow<FileSortMode> = _fileSort.asStateFlow()

    private val _fileQuery = MutableStateFlow("")
    val fileQuery: StateFlow<String> = _fileQuery.asStateFlow()

    private val _localFiles = MutableStateFlow<List<LocalFileItem>>(emptyList())
    val localFiles: StateFlow<List<LocalFileItem>> = _localFiles.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _browserTabs = MutableStateFlow(
        listOf(
            BrowserTabState(
                id = UUID.randomUUID().toString(),
                url = "https://www.google.com",
                title = "Google"
            )
        )
    )
    val browserTabs: StateFlow<List<BrowserTabState>> = _browserTabs.asStateFlow()

    private val _activeBrowserTabId = MutableStateFlow(_browserTabs.value.first().id)
    val activeBrowserTabId: StateFlow<String> = _activeBrowserTabId.asStateFlow()

    private val _pendingBrowserDownloadUrl = MutableStateFlow<String?>(null)
    val pendingBrowserDownloadUrl: StateFlow<String?> = _pendingBrowserDownloadUrl.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<BrowserHistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredFiles: StateFlow<List<LocalFileItem>> = combine(
        _localFiles, _fileCategory, _fileSort, _fileQuery
    ) { files, category, sort, query ->
        val trimmed = query.trim().lowercase()
        files.filter { item ->
            (category == FileCategory.ALL || item.category == category) &&
                (trimmed.isEmpty() || item.name.lowercase().contains(trimmed))
        }.let { list ->
            when (sort) {
                FileSortMode.DATE_DESC -> list.sortedByDescending { it.lastModifiedMs }
                FileSortMode.NAME_ASC -> list.sortedBy { it.name.lowercase() }
                FileSortMode.SIZE_DESC -> list.sortedByDescending { it.sizeBytes }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _providers = MutableStateFlow(app.providerRegistry.getCapabilities())
    val providers: StateFlow<List<ProviderCapability>> = _providers.asStateFlow()

    init {
        viewModelScope.launch {
            settings.collect { s ->
                backendApiClient.updateConfig(s.backendBaseUrl, s.backendApiVersion)
                _providers.value = app.providerRegistry.getCapabilities()
            }
        }
        viewModelScope.launch {
            downloads.collect { list ->
                refreshFilesInternal(list)
            }
        }
        viewModelScope.launch {
            downloadEngine.engineEvents.collect { msg ->
                if (!msg.isNullOrBlank()) {
                    _toastMessage.value = msg
                    downloadEngine.clearEvent()
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.FILES || tab == AppTab.HOME || tab == AppTab.SETTINGS) {
            refreshLocalFiles()
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
    }

    fun clearUrlInput() {
        _urlInput.value = ""
        _analysisState.value = AnalysisUiState.Idle
    }

    fun analyzeUrl(rawUrl: String = _urlInput.value) {
        val target = rawUrl.trim()
        _urlInput.value = target
        _analysisState.value = AnalysisUiState.Loading
        viewModelScope.launch {
            val result = analyzer.analyze(target)
            _analysisState.value = AnalysisUiState.Done(result)
        }
    }

    fun dismissAnalysis() {
        _analysisState.value = AnalysisUiState.Idle
    }

    fun startDownloadFromAnalysis(result: UrlAnalysisResult.Success, allowDuplicate: Boolean = false) {
        val format = result.formats.firstOrNull()
        val req = EnqueueRequest(
            sourceUrl = result.originalUrl,
            resolvedUrl = format?.url ?: result.resolvedUrl,
            fileName = result.fileName,
            mimeType = format?.mimeType ?: result.mimeType,
            totalBytes = format?.sizeBytes ?: result.contentLength,
            supportsResume = format?.supportsResume ?: result.supportsResume,
            allowDuplicate = allowDuplicate
        )
        viewModelScope.launch {
            when (val res = downloadEngine.enqueue(req)) {
                is EnqueueResult.Enqueued -> {
                    _analysisState.value = AnalysisUiState.Idle
                    _duplicatePrompt.value = null
                    _selectedTab.value = AppTab.DOWNLOADS
                    _toastMessage.value = "Queued: ${req.fileName}"
                }

                is EnqueueResult.DuplicateFound -> {
                    _duplicatePrompt.value = req to res.existing
                }

                is EnqueueResult.Rejected -> {
                    _toastMessage.value = res.reason
                }
            }
        }
    }

    fun confirmDuplicateDownload() {
        val pair = _duplicatePrompt.value ?: return
        _duplicatePrompt.value = null
        val forced = pair.first.copy(allowDuplicate = true)
        viewModelScope.launch {
            when (val res = downloadEngine.enqueue(forced)) {
                is EnqueueResult.Enqueued -> {
                    _analysisState.value = AnalysisUiState.Idle
                    _selectedTab.value = AppTab.DOWNLOADS
                    _toastMessage.value = "Queued: ${forced.fileName}"
                }

                is EnqueueResult.Rejected -> _toastMessage.value = res.reason
                is EnqueueResult.DuplicateFound -> Unit
            }
        }
    }

    fun dismissDuplicatePrompt() {
        _duplicatePrompt.value = null
    }

    fun setDownloadFilter(filter: DownloadFilter) {
        _downloadFilter.value = filter
    }

    fun pauseDownload(id: Long) = downloadEngine.pause(id)
    fun resumeDownload(id: Long) = downloadEngine.resume(id)
    fun cancelDownload(id: Long) = downloadEngine.cancel(id)
    fun retryDownload(id: Long) = downloadEngine.retry(id)
    fun pauseAllDownloads() = downloadEngine.pauseAll()

    fun deleteDownload(id: Long, deleteFileToo: Boolean) {
        downloadEngine.deleteEntry(id, deleteFileToo)
        refreshLocalFiles()
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch {
            repository.clearFinishedDownloads()
        }
    }

    fun setFileCategory(category: FileCategory) {
        _fileCategory.value = category
    }

    fun setFileSort(sort: FileSortMode) {
        _fileSort.value = sort
    }

    fun setFileQuery(query: String) {
        _fileQuery.value = query
    }

    fun refreshLocalFiles() {
        viewModelScope.launch {
            refreshFilesInternal(downloads.value)
        }
    }

    private suspend fun refreshFilesInternal(dbDownloads: List<DownloadEntity>) {
        withContext(Dispatchers.IO) {
            val files = storageManager.listLocalFiles(dbDownloads)
            val stats = storageManager.calculateStorageStats(files)
            _localFiles.value = files
            _storageStats.value = stats
        }
    }

    fun openFile(path: String, mimeType: String) {
        storageManager.openFile(path, mimeType).onFailure {
            _toastMessage.value = it.message ?: "Unable to open file."
        }
    }

    fun shareFile(path: String, mimeType: String) {
        storageManager.shareFile(path, mimeType).onFailure {
            _toastMessage.value = it.message ?: "Unable to share file."
        }
    }

    fun renameFile(item: LocalFileItem, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            storageManager.renameFile(item.path, newName).onSuccess { newFile ->
                item.downloadId?.let { id ->
                    repository.updateFileLocation(id, newFile.name, newFile.absolutePath)
                }
                refreshFilesInternal(downloads.value)
                _toastMessage.value = "Renamed to ${newFile.name}"
            }.onFailure {
                _toastMessage.value = it.message ?: "Rename failed."
            }
        }
    }

    fun deleteFile(item: LocalFileItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = storageManager.deleteFile(item.path)
            if (ok) {
                refreshFilesInternal(downloads.value)
                _toastMessage.value = "Deleted ${item.name}"
            } else {
                _toastMessage.value = "Could not delete file."
            }
        }
    }

    // Browser management
    fun openUrlInBrowser(url: String) {
        val normalized = FormatUtils.normalizeBrowserInput(url)
        updateTabState(_activeBrowserTabId.value) { it.copy(url = normalized, errorMessage = null, isSslError = false) }
        _selectedTab.value = AppTab.BROWSER
    }

    fun addBrowserTab(url: String = "https://www.google.com") {
        val newTab = BrowserTabState(
            id = UUID.randomUUID().toString(),
            url = FormatUtils.normalizeBrowserInput(url),
            title = "New Tab",
            isDesktopMode = settings.value.browserDesktopDefault
        )
        _browserTabs.value = _browserTabs.value + newTab
        _activeBrowserTabId.value = newTab.id
    }

    fun selectBrowserTab(id: String) {
        if (_browserTabs.value.any { it.id == id }) {
            _activeBrowserTabId.value = id
        }
    }

    fun closeBrowserTab(id: String) {
        val current = _browserTabs.value
        if (current.size <= 1) {
            updateTabState(current.first().id) {
                it.copy(url = "https://www.google.com", title = "Google", errorMessage = null, isSslError = false)
            }
            return
        }
        val remaining = current.filterNot { it.id == id }
        _browserTabs.value = remaining
        if (_activeBrowserTabId.value == id) {
            _activeBrowserTabId.value = remaining.last().id
        }
    }

    fun updateTabState(tabId: String, transform: (BrowserTabState) -> BrowserTabState) {
        _browserTabs.value = _browserTabs.value.map { tab ->
            if (tab.id == tabId) transform(tab) else tab
        }
    }

    fun recordBrowserHistory(title: String, url: String) {
        if (!settings.value.browserSaveHistory) return
        viewModelScope.launch {
            repository.addHistory(title, url)
        }
    }

    fun toggleBookmark(title: String, url: String) {
        viewModelScope.launch {
            val added = repository.toggleBookmark(title, url)
            _toastMessage.value = if (added) "Bookmark saved" else "Bookmark removed"
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmarkById(id) }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { repository.deleteHistoryById(id) }
    }

    fun clearBrowsingHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _toastMessage.value = "History cleared"
        }
    }

    fun promptBrowserDownload(url: String) {
        _pendingBrowserDownloadUrl.value = url
    }

    fun dismissBrowserDownloadPrompt() {
        _pendingBrowserDownloadUrl.value = null
    }

    fun confirmBrowserDownloadInspect() {
        val url = _pendingBrowserDownloadUrl.value ?: return
        _pendingBrowserDownloadUrl.value = null
        _selectedTab.value = AppTab.HOME
        analyzeUrl(url)
    }

    fun clearAppCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                NetworkUtils.clearDirectoryContents(app.cacheDir)
            }
            runCatching {
                WebView(app).apply {
                    clearCache(true)
                    clearFormData()
                    destroy()
                }
                WebStorage.getInstance().deleteAllData()
            }
            _toastMessage.value = "Cache cleared"
        }
    }

    // Settings mutations
    fun setThemeMode(mode: ThemeMode) = savePref(AppRepository.KEY_THEME, mode.name)
    fun setLanguage(language: AppLanguage) = savePref(AppRepository.KEY_LANGUAGE, language.code)
    fun setMaxConcurrent(value: Int) = savePref(AppRepository.KEY_MAX_CONCURRENT, value.coerceIn(1, 5).toString())
    fun setWifiOnly(enabled: Boolean) = savePref(AppRepository.KEY_WIFI_ONLY, enabled.toString())
    fun setNotificationsEnabled(enabled: Boolean) = savePref(AppRepository.KEY_NOTIFICATIONS, enabled.toString())
    fun setAutoRetry(enabled: Boolean) = savePref(AppRepository.KEY_AUTO_RETRY, enabled.toString())
    fun setExportToPublic(enabled: Boolean) = savePref(AppRepository.KEY_EXPORT_PUBLIC, enabled.toString())
    fun setBrowserJs(enabled: Boolean) = savePref(AppRepository.KEY_BROWSER_JS, enabled.toString())
    fun setBrowserSaveHistory(enabled: Boolean) = savePref(AppRepository.KEY_BROWSER_HISTORY, enabled.toString())
    fun setBrowserDesktopDefault(enabled: Boolean) = savePref(AppRepository.KEY_BROWSER_DESKTOP, enabled.toString())

    fun saveBackendConfig(baseUrl: String, version: String) {
        viewModelScope.launch {
            repository.setPreference(AppRepository.KEY_BACKEND_URL, baseUrl.trim())
            repository.setPreference(AppRepository.KEY_BACKEND_VERSION, version.trim().ifBlank { "v1" })
            backendApiClient.updateConfig(baseUrl, version)
            _providers.value = app.providerRegistry.getCapabilities()
            _toastMessage.value = "Backend configuration saved"
        }
    }

    fun getDownloadDirectoryPath(): String = storageManager.getDownloadDirectory().absolutePath

    fun getDownloadsDirectoryFile(): File = storageManager.getDownloadDirectory()

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    private fun savePref(key: String, value: String) {
        viewModelScope.launch {
            repository.setPreference(key, value)
        }
    }
}

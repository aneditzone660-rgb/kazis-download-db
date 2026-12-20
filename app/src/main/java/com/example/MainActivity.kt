package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.models.DownloadStatus
import com.example.notifications.DownloadNotificationHelper
import com.example.ui.components.AnalysisResultDialog
import com.example.ui.components.DuplicateDownloadDialog
import com.example.ui.components.KazisSplashOverlay
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KazisTubeTheme
import com.example.viewmodel.AnalysisUiState
import com.example.viewmodel.AppTab
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            KazisTubeRoot(viewModel = viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val openTab = intent.getStringExtra(DownloadNotificationHelper.EXTRA_OPEN_TAB)
        if (openTab == "downloads") {
            viewModel.selectTab(AppTab.DOWNLOADS)
        } else if (openTab == "files") {
            viewModel.selectTab(AppTab.FILES)
        }

        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!shared.isNullOrBlank()) {
                val urlCandidate = Regex("https?://\\S+").find(shared)?.value ?: shared
                viewModel.updateUrlInput(urlCandidate)
                viewModel.selectTab(AppTab.HOME)
                viewModel.analyzeUrl(urlCandidate)
            }
        }
    }
}

private data class NavTabItem(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun KazisTubeRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val duplicatePrompt by viewModel.duplicatePrompt.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadFilter by viewModel.downloadFilter.collectAsStateWithLifecycle()
    val files by viewModel.filteredFiles.collectAsStateWithLifecycle()
    val fileCategory by viewModel.fileCategory.collectAsStateWithLifecycle()
    val fileSort by viewModel.fileSort.collectAsStateWithLifecycle()
    val fileQuery by viewModel.fileQuery.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val browserTabs by viewModel.browserTabs.collectAsStateWithLifecycle()
    val activeBrowserTabId by viewModel.activeBrowserTabId.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val pendingBrowserDownload by viewModel.pendingBrowserDownloadUrl.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val strings = stringsFor(settings.language)
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by remember { mutableStateOf(true) }
    var hasOpenedBrowser by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == AppTab.BROWSER) {
            hasOpenedBrowser = true
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { _ -> }
    )

    LaunchedEffect(Unit) {
        delay(850L)
        showSplash = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = selectedTab != AppTab.HOME) {
        viewModel.selectTab(AppTab.HOME)
    }

    val activeDownloadCount = downloads.count {
        it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name
    }

    val navItems = listOf(
        NavTabItem(AppTab.HOME, strings.tabHome, Icons.Rounded.Home, Icons.Outlined.Home),
        NavTabItem(AppTab.BROWSER, strings.tabBrowser, Icons.Rounded.Language, Icons.Outlined.Language),
        NavTabItem(AppTab.DOWNLOADS, strings.tabDownloads, Icons.Rounded.Download, Icons.Outlined.Download),
        NavTabItem(AppTab.FILES, strings.tabFiles, Icons.Rounded.Folder, Icons.Outlined.Folder),
        NavTabItem(AppTab.SETTINGS, strings.tabSettings, Icons.Rounded.Settings, Icons.Outlined.Settings)
    )

    KazisTubeTheme(themeMode = settings.themeMode) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            navItems.forEach { item ->
                                val isSelected = selectedTab == item.tab
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    modifier = Modifier.testTag("nav_tab_${item.tab.name.lowercase()}"),
                                    icon = {
                                        if (item.tab == AppTab.DOWNLOADS && activeDownloadCount > 0) {
                                            BadgedBox(
                                                badge = { Badge { Text(activeDownloadCount.toString()) } }
                                            ) {
                                                Icon(
                                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = item.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // Lazy-initialize WebView on first Browser visit, then keep alive to preserve state.
                        val browserVisible = selectedTab == AppTab.BROWSER
                        if (hasOpenedBrowser || browserVisible) {
                            BrowserScreen(
                                isVisible = browserVisible,
                                tabs = browserTabs,
                                activeTabId = activeBrowserTabId,
                                bookmarks = bookmarks,
                                history = history,
                                settings = settings,
                                onUpdateTab = viewModel::updateTabState,
                                onAddTab = { viewModel.addBrowserTab() },
                                onSelectTab = viewModel::selectBrowserTab,
                                onCloseTab = viewModel::closeBrowserTab,
                                onRecordHistory = viewModel::recordBrowserHistory,
                                onToggleBookmark = viewModel::toggleBookmark,
                                onDeleteBookmark = viewModel::deleteBookmark,
                                onDeleteHistory = viewModel::deleteHistoryEntry,
                                onClearHistory = viewModel::clearBrowsingHistory,
                                onDownloadDetected = viewModel::promptBrowserDownload,
                                onSetJsEnabled = viewModel::setBrowserJs,
                                onSetSaveHistory = viewModel::setBrowserSaveHistory,
                                onSetDesktopDefault = viewModel::setBrowserDesktopDefault,
                                onClearCache = viewModel::clearAppCache,
                                onShowMessage = viewModel::showToast,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(if (browserVisible) 1f else 0f)
                                    .alpha(if (browserVisible) 1f else 0f)
                            )
                        }

                        when (selectedTab) {
                            AppTab.HOME -> HomeScreen(
                                urlInput = urlInput,
                                isAnalyzing = analysisState is AnalysisUiState.Loading,
                                downloads = downloads,
                                storageStats = storageStats,
                                onUrlChange = viewModel::updateUrlInput,
                                onAnalyze = { viewModel.analyzeUrl() },
                                onClear = viewModel::clearUrlInput,
                                onOpenBrowser = { viewModel.selectTab(AppTab.BROWSER) },
                                onOpenDownloads = { viewModel.selectTab(AppTab.DOWNLOADS) },
                                onOpenFiles = { viewModel.selectTab(AppTab.FILES) },
                                onShowMessage = viewModel::showToast,
                                modifier = Modifier.fillMaxSize().zIndex(2f)
                            )

                            AppTab.DOWNLOADS -> DownloadsScreen(
                                downloads = downloads,
                                filter = downloadFilter,
                                onFilterChange = viewModel::setDownloadFilter,
                                onPause = viewModel::pauseDownload,
                                onResume = viewModel::resumeDownload,
                                onCancel = viewModel::cancelDownload,
                                onRetry = viewModel::retryDownload,
                                onDelete = viewModel::deleteDownload,
                                onOpenFile = viewModel::openFile,
                                onPauseAll = viewModel::pauseAllDownloads,
                                onClearFinished = viewModel::clearFinishedDownloads,
                                modifier = Modifier.fillMaxSize().zIndex(2f)
                            )

                            AppTab.FILES -> FilesScreen(
                                files = files,
                                category = fileCategory,
                                sortMode = fileSort,
                                searchQuery = fileQuery,
                                onCategoryChange = viewModel::setFileCategory,
                                onSortChange = viewModel::setFileSort,
                                onQueryChange = viewModel::setFileQuery,
                                onRefresh = viewModel::refreshLocalFiles,
                                onOpenFile = { viewModel.openFile(it.path, it.mimeType) },
                                onShareFile = { viewModel.shareFile(it.path, it.mimeType) },
                                onRenameFile = viewModel::renameFile,
                                onDeleteFile = viewModel::deleteFile,
                                modifier = Modifier.fillMaxSize().zIndex(2f)
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                storageStats = storageStats,
                                downloadDirectoryPath = viewModel.getDownloadDirectoryPath(),
                                providers = providers,
                                onThemeChange = viewModel::setThemeMode,
                                onLanguageChange = viewModel::setLanguage,
                                onMaxConcurrentChange = viewModel::setMaxConcurrent,
                                onWifiOnlyChange = viewModel::setWifiOnly,
                                onNotificationsChange = viewModel::setNotificationsEnabled,
                                onAutoRetryChange = viewModel::setAutoRetry,
                                onExportPublicChange = viewModel::setExportToPublic,
                                onBrowserJsChange = viewModel::setBrowserJs,
                                onBrowserHistorySaveChange = viewModel::setBrowserSaveHistory,
                                onBrowserDesktopDefaultChange = viewModel::setBrowserDesktopDefault,
                                onClearHistory = viewModel::clearBrowsingHistory,
                                onClearCache = viewModel::clearAppCache,
                                onSaveBackendConfig = viewModel::saveBackendConfig,
                                modifier = Modifier.fillMaxSize().zIndex(2f)
                            )

                            AppTab.BROWSER -> Unit
                        }
                    }
                }

                // URL Analysis Result Dialog
                when (val state = analysisState) {
                    is AnalysisUiState.Done -> AnalysisResultDialog(
                        result = state.result,
                        onStartDownload = { viewModel.startDownloadFromAnalysis(it) },
                        onOpenInBrowser = { viewModel.openUrlInBrowser(it) },
                        onDismiss = viewModel::dismissAnalysis
                    )

                    else -> Unit
                }

                // Duplicate Download Prompt
                duplicatePrompt?.let { (_, existing) ->
                    DuplicateDownloadDialog(
                        existing = existing,
                        onConfirm = viewModel::confirmDuplicateDownload,
                        onDismiss = viewModel::dismissDuplicatePrompt
                    )
                }

                // Browser Download Capture Confirmation Dialog
                pendingBrowserDownload?.let { url ->
                    AlertDialog(
                        onDismissRequest = viewModel::dismissBrowserDownloadPrompt,
                        title = { Text(strings.downloadPromptTitle) },
                        text = {
                            Text("${strings.downloadPromptBody}\n\n$url")
                        },
                        confirmButton = {
                            Button(onClick = viewModel::confirmBrowserDownloadInspect) {
                                Text(strings.analyzeAndDownload)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = viewModel::dismissBrowserDownloadPrompt) {
                                Text(strings.cancel)
                            }
                        }
                    )
                }

                // Branded Splash Overlay
                KazisSplashOverlay(visible = showSplash)
            }
        }
    }
}

package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.database.BookmarkEntity
import com.example.database.BrowserHistoryEntity
import com.example.models.AppSettings
import com.example.models.BrowserTabState
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseError
import com.example.utils.FormatUtils

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    isVisible: Boolean,
    tabs: List<BrowserTabState>,
    activeTabId: String,
    bookmarks: List<BookmarkEntity>,
    history: List<BrowserHistoryEntity>,
    settings: AppSettings,
    onUpdateTab: (String, (BrowserTabState) -> BrowserTabState) -> Unit,
    onAddTab: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onRecordHistory: (String, String) -> Unit,
    onToggleBookmark: (String, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDownloadDetected: (String) -> Unit,
    onSetJsEnabled: (Boolean) -> Unit,
    onSetSaveHistory: (Boolean) -> Unit,
    onSetDesktopDefault: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
    var addressText by remember(activeTab.id, activeTab.url) { mutableStateOf(activeTab.url) }
    var showMenu by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showTabsSheet by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val webViews = remember { mutableStateMapOf<String, WebView>() }

    // Clean up WebViews for closed tabs
    LaunchedEffect(tabs) {
        val aliveIds = tabs.map { it.id }.toSet()
        val staleIds = webViews.keys.filter { it !in aliveIds }
        staleIds.forEach { id ->
            webViews.remove(id)?.destroy()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViews.values.forEach { it.destroy() }
            webViews.clear()
        }
    }

    val isBookmarked = bookmarks.any { it.url == activeTab.url }

    fun getOrCreateWebView(tab: BrowserTabState): WebView {
        webViews[tab.id]?.let { existing ->
            existing.settings.javaScriptEnabled = settings.browserJavaScriptEnabled
            existing.settings.userAgentString = if (tab.isDesktopMode) DESKTOP_USER_AGENT else null
            return existing
        }

        val appSettings = settings
        return WebView(context).apply {
            this.settings.apply {
                javaScriptEnabled = appSettings.browserJavaScriptEnabled
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = true
                }
                userAgentString = if (tab.isDesktopMode) DESKTOP_USER_AGENT else null
            }

            // Security: NEVER call addJavascriptInterface on arbitrary websites.
            setDownloadListener { downloadUrl, _, _, _, _ ->
                if (!downloadUrl.isNullOrBlank()) {
                    onDownloadDetected(downloadUrl)
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    onUpdateTab(tab.id) {
                        it.copy(progress = newProgress, isLoading = newProgress < 100)
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) {
                        onUpdateTab(tab.id) { it.copy(title = title) }
                    }
                }
            }

            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    val safeUrl = url.orEmpty()
                    onUpdateTab(tab.id) {
                        it.copy(
                            url = safeUrl,
                            isLoading = true,
                            errorMessage = null,
                            isSslError = false,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = url.orEmpty()
                    val title = view?.title.orEmpty().ifBlank { safeUrl }
                    onUpdateTab(tab.id) {
                        it.copy(
                            url = safeUrl,
                            title = title,
                            isLoading = false,
                            progress = 100,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false
                        )
                    }
                    if (safeUrl.startsWith("https://") || safeUrl.startsWith("http://")) {
                        onRecordHistory(title, safeUrl)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        onUpdateTab(tab.id) {
                            it.copy(
                                isLoading = false,
                                isSslError = false,
                                errorMessage = error?.description?.toString() ?: "Failed to load webpage."
                            )
                        }
                    }
                }

                // Security: STRICTLY cancel SSL errors; never bypass certificate verification.
                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?
                ) {
                    handler?.cancel()
                    onUpdateTab(tab.id) {
                        it.copy(
                            isLoading = false,
                            isSslError = true,
                            errorMessage = "SSL certificate validation failed."
                        )
                    }
                }

                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val uri = request?.url ?: return false
                    val scheme = uri.scheme?.lowercase() ?: return false
                    return when (scheme) {
                        "https", "http" -> false
                        else -> true // Block unsafe custom schemes from auto-executing
                    }
                }
            }

            loadUrl(tab.url)
        }.also { webViews[tab.id] = it }
    }

    val activeWebView = webViews[activeTab.id]

    // Navigate when tab URL is changed externally (e.g. from Home analysis dialog)
    LaunchedEffect(activeTab.id, activeTab.url) {
        val wv = webViews[activeTab.id]
        if (wv != null && wv.url != activeTab.url && activeTab.url.isNotBlank() &&
            !activeTab.isLoading && activeTab.errorMessage == null
        ) {
            wv.loadUrl(activeTab.url)
        }
    }

    BackHandler(enabled = isVisible && activeTab.canGoBack) {
        activeWebView?.goBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Browser Address Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            val home = "https://www.google.com"
                            addressText = home
                            onUpdateTab(activeTab.id) { it.copy(url = home, errorMessage = null, isSslError = false) }
                            webViews[activeTab.id]?.loadUrl(home)
                        },
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(
                            Icons.Rounded.Home,
                            contentDescription = strings.tabHome,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_address_input"),
                        placeholder = {
                            Text(
                                strings.browserHint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (activeTab.url.startsWith("https://")) Icons.Rounded.Lock else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (activeTab.url.startsWith("https://")) EmeraldSuccess else RoseError,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            val target = FormatUtils.normalizeBrowserInput(addressText)
                            addressText = target
                            onUpdateTab(activeTab.id) { it.copy(url = target, errorMessage = null, isSslError = false) }
                            webViews[activeTab.id]?.loadUrl(target)
                        })
                    )

                    IconButton(
                        onClick = { showTabsSheet = true },
                        modifier = Modifier.testTag("browser_tabs_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onSurface),
                            color = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            Text(
                                text = tabs.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("browser_menu_button")
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.bookmarks) },
                                leadingIcon = { Icon(Icons.Rounded.Bookmark, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showBookmarksSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.history) },
                                leadingIcon = { Icon(Icons.Rounded.History, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showHistorySheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.desktopSite + if (activeTab.isDesktopMode) " ✓" else "") },
                                leadingIcon = { Icon(Icons.Rounded.DesktopWindows, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    val next = !activeTab.isDesktopMode
                                    onUpdateTab(activeTab.id) { it.copy(isDesktopMode = next) }
                                    webViews[activeTab.id]?.let { wv ->
                                        wv.settings.userAgentString = if (next) DESKTOP_USER_AGENT else null
                                        wv.reload()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.copyUrl) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("url", activeTab.url))
                                    onShowMessage(strings.urlCopied)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.shareUrl) },
                                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, activeTab.url)
                                    }
                                    context.startActivity(Intent.createChooser(share, strings.shareUrl))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.openExternal) },
                                leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)))
                                    }
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(strings.browserSettings) },
                                leadingIcon = { Icon(Icons.Rounded.Security, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showSettingsDialog = true
                                }
                            )
                        }
                    }
                }

                if (activeTab.isLoading && activeTab.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { activeTab.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // WebView Viewport
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            androidx.compose.runtime.key(activeTab.id) {
                AndroidView(
                    factory = { getOrCreateWebView(activeTab) },
                    update = { wv ->
                        wv.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.GONE
                        wv.settings.javaScriptEnabled = settings.browserJavaScriptEnabled
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (activeTab.errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (activeTab.isSslError) Icons.Rounded.Security else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = RoseError,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (activeTab.isSslError) strings.sslErrorTitle else strings.loadErrorTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (activeTab.isSslError) strings.sslErrorBody else activeTab.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!activeTab.isSslError) {
                            Spacer(Modifier.height(18.dp))
                            Button(onClick = {
                                onUpdateTab(activeTab.id) { it.copy(errorMessage = null, isSslError = false) }
                                webViews[activeTab.id]?.reload()
                            }) {
                                Text(strings.retry)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Browser Control Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { webViews[activeTab.id]?.goBack() },
                    enabled = activeTab.canGoBack,
                    modifier = Modifier.testTag("browser_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                IconButton(
                    onClick = { webViews[activeTab.id]?.goForward() },
                    enabled = activeTab.canGoForward,
                    modifier = Modifier.testTag("browser_forward_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                }
                IconButton(
                    onClick = {
                        if (activeTab.isLoading) {
                            webViews[activeTab.id]?.stopLoading()
                            onUpdateTab(activeTab.id) { it.copy(isLoading = false) }
                        } else {
                            webViews[activeTab.id]?.reload()
                        }
                    },
                    modifier = Modifier.testTag("browser_refresh_button")
                ) {
                    Icon(
                        imageVector = if (activeTab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                        contentDescription = if (activeTab.isLoading) "Stop" else strings.refresh
                    )
                }
                IconButton(
                    onClick = { onToggleBookmark(activeTab.title, activeTab.url) },
                    modifier = Modifier.testTag("browser_bookmark_button")
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = strings.bookmarks,
                        tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onAddTab,
                    modifier = Modifier.testTag("browser_new_tab_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = strings.newTab)
                }
            }
        }
    }

    if (showBookmarksSheet) {
        ModalBottomSheet(onDismissRequest = { showBookmarksSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(strings.bookmarks, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                if (bookmarks.isEmpty()) {
                    Text(
                        strings.noBookmarks,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks, key = { it.id }) { bm ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showBookmarksSheet = false
                                        addressText = bm.url
                                        onUpdateTab(activeTab.id) { it.copy(url = bm.url, errorMessage = null, isSslError = false) }
                                        webViews[activeTab.id]?.loadUrl(bm.url)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bm.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = strings.delete, tint = RoseError)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.history, style = MaterialTheme.typography.titleLarge)
                    if (history.isNotEmpty()) {
                        TextButton(onClick = onClearHistory) {
                            Text(strings.clearHistory, color = RoseError)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (history.isEmpty()) {
                    Text(
                        strings.noHistory,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(history, key = { it.id }) { entry ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showHistorySheet = false
                                        addressText = entry.url
                                        onUpdateTab(activeTab.id) { it.copy(url = entry.url, errorMessage = null, isSslError = false) }
                                        webViews[activeTab.id]?.loadUrl(entry.url)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(entry.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteHistory(entry.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = strings.delete)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showTabsSheet) {
        ModalBottomSheet(onDismissRequest = { showTabsSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${strings.tabs} (${tabs.size})", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        onAddTab()
                        showTabsSheet = false
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.newTab)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tabs, key = { it.id }) { tab ->
                        val selected = tab.id == activeTabId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectTab(tab.id)
                                    showTabsSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Tab, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tab.title.ifBlank { tab.url }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tab.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onCloseTab(tab.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = strings.closeTab)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text(strings.browserSettings) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.javascriptEnabled, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.browserJavaScriptEnabled, onCheckedChange = onSetJsEnabled)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.saveBrowsingHistory, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.browserSaveHistory, onCheckedChange = onSetSaveHistory)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.desktopByDefault, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.browserDesktopDefault, onCheckedChange = onSetDesktopDefault)
                    }
                    HorizontalDivider()
                    TextButton(onClick = {
                        onClearCache()
                        showSettingsDialog = false
                    }) {
                        Text(strings.clearCache, color = RoseError)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }
}

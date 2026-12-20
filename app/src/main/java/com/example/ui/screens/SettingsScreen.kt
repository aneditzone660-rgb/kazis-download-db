package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.models.AppLanguage
import com.example.models.AppSettings
import com.example.models.ProviderCapability
import com.example.models.StorageStats
import com.example.models.ThemeMode
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseError
import com.example.utils.FormatUtils

@Composable
fun SettingsScreen(
    settings: AppSettings,
    storageStats: StorageStats,
    downloadDirectoryPath: String,
    providers: List<ProviderCapability>,
    onThemeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onMaxConcurrentChange: (Int) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onNotificationsChange: (Boolean) -> Unit,
    onAutoRetryChange: (Boolean) -> Unit,
    onExportPublicChange: (Boolean) -> Unit,
    onBrowserJsChange: (Boolean) -> Unit,
    onBrowserHistorySaveChange: (Boolean) -> Unit,
    onBrowserDesktopDefaultChange: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
    onSaveBackendConfig: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var backendUrlInput by remember(settings.backendBaseUrl) { mutableStateOf(settings.backendBaseUrl) }
    var backendVersionInput by remember(settings.backendApiVersion) { mutableStateOf(settings.backendApiVersion) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Appearance & Language
        item {
            SettingsCard(title = strings.sectionAppearance, icon = Icons.Rounded.Palette) {
                Text(strings.themeLabel, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        ThemeMode.DARK to strings.themeDark,
                        ThemeMode.LIGHT to strings.themeLight,
                        ThemeMode.SYSTEM to strings.themeSystem
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeChange(mode) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                selectedLabelColor = MaterialTheme.colorScheme.secondary
                            )
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.language == lang,
                            onClick = { onLanguageChange(lang) },
                            label = { Text(lang.label) },
                            modifier = Modifier.testTag("lang_chip_${lang.code}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                selectedLabelColor = MaterialTheme.colorScheme.secondary
                            )
                        )
                    }
                }
            }
        }

        // Download Engine Settings
        item {
            SettingsCard(title = strings.sectionDownloads, icon = Icons.Rounded.Notifications) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.maxConcurrent, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        settings.maxConcurrentDownloads.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Slider(
                    value = settings.maxConcurrentDownloads.toFloat(),
                    onValueChange = { onMaxConcurrentChange(it.toInt()) },
                    valueRange = 1f..5f,
                    steps = 3
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ToggleRow(
                    title = strings.wifiOnly,
                    subtitle = strings.wifiOnlyDesc,
                    checked = settings.wifiOnly,
                    onCheckedChange = onWifiOnlyChange,
                    icon = Icons.Rounded.Wifi
                )
                ToggleRow(
                    title = strings.notificationsLabel,
                    checked = settings.notificationsEnabled,
                    onCheckedChange = onNotificationsChange
                )
                ToggleRow(
                    title = strings.autoRetryLabel,
                    checked = settings.autoRetry,
                    onCheckedChange = onAutoRetryChange
                )
                ToggleRow(
                    title = strings.exportPublicLabel,
                    subtitle = strings.exportPublicDesc,
                    checked = settings.exportToPublicDownloads,
                    onCheckedChange = onExportPublicChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                        Text(strings.downloadDirectory, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        text = downloadDirectoryPath,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Browser & Privacy
        item {
            SettingsCard(title = strings.sectionBrowser, icon = Icons.Rounded.Language) {
                ToggleRow(
                    title = strings.javascriptEnabled,
                    checked = settings.browserJavaScriptEnabled,
                    onCheckedChange = onBrowserJsChange
                )
                ToggleRow(
                    title = strings.saveBrowsingHistory,
                    checked = settings.browserSaveHistory,
                    onCheckedChange = onBrowserHistorySaveChange
                )
                ToggleRow(
                    title = strings.desktopByDefault,
                    checked = settings.browserDesktopDefault,
                    onCheckedChange = onBrowserDesktopDefaultChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = onClearHistory, modifier = Modifier.testTag("settings_clear_history_button")) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(strings.clearBrowsingHistory, color = RoseError)
                    }
                }
                TextButton(onClick = onClearCache, modifier = Modifier.testTag("settings_clear_cache_button")) {
                    Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(strings.clearAppCache)
                }
            }
        }

        // Providers & Future Backend Compatibility
        item {
            SettingsCard(title = strings.sectionProviders, icon = Icons.Rounded.Api) {
                Text(
                    strings.providersSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                providers.forEach { p ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (p.enabled) "ON" else "STANDBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p.enabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(p.statusNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Text(p.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(strings.backendConfigTitle, style = MaterialTheme.typography.titleSmall)
                Text(
                    strings.backendSaveNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = backendUrlInput,
                    onValueChange = { backendUrlInput = it },
                    label = { Text(strings.backendUrlHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("backend_url_input")
                )
                OutlinedTextField(
                    value = backendVersionInput,
                    onValueChange = { backendVersionInput = it },
                    label = { Text(strings.backendApiVersion) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveBackendConfig(backendUrlInput, backendVersionInput) },
                    modifier = Modifier.align(Alignment.End).testTag("save_backend_config_button")
                ) {
                    Text(strings.save)
                }
            }
        }

        // Storage Breakdown
        item {
            SettingsCard(title = strings.sectionStorage, icon = Icons.Rounded.Storage) {
                StorageRow("Videos", storageStats.videoBytes)
                StorageRow("Audio", storageStats.audioBytes)
                StorageRow("Documents", storageStats.documentBytes)
                StorageRow("Other", storageStats.otherBytes)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                StorageRow(strings.usedByApp, storageStats.appDownloadsBytes, highlight = true)
                StorageRow(strings.freeSpace, storageStats.availableBytes)
            }
        }

        // About & Legal
        item {
            SettingsCard(title = strings.sectionAbout, icon = Icons.Rounded.Info) {
                TextButton(onClick = { showPrivacyDialog = true }) {
                    Icon(Icons.Rounded.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(strings.privacyPolicy)
                }
                TextButton(onClick = { showAboutDialog = true }) {
                    Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(strings.aboutKazisTube)
                }
                Text(
                    text = "${strings.appName} ${strings.brandBy} • ${strings.versionLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(strings.privacyPolicy) },
            text = { Text(strings.privacyPolicyText) },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text(strings.close) } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("${strings.aboutKazisTube} (${strings.versionLabel})") },
            text = { Text(strings.aboutText) },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text(strings.close) } }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
            }
            Column {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StorageRow(label: String, bytes: Long, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            color = if (highlight) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = FormatUtils.formatBytes(bytes),
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
        )
    }
}

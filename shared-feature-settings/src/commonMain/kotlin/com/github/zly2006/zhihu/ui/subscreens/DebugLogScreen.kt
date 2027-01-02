/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.github.zly2006.zhihu.ui.subscreens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.platform.platformName
import com.github.zly2006.zhihu.runtime.platform.rememberAppVersionInfo
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.components.AppDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppEmptyState
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppScaffold
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingItemWithSwitch
import com.github.zly2006.zhihu.ui.components.SettingsContent
import com.github.zly2006.zhihu.ui.components.appGroupedPageBackground
import com.github.zly2006.zhihu.ui.components.appPageTitleBarScroll
import com.github.zly2006.zhihu.ui.components.rememberAppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.platform.rememberPlainTextClipboard
import com.github.zly2006.zhihu.ui.rememberSetting
import com.github.zly2006.zhihu.util.AppLogLevel
import com.github.zly2006.zhihu.util.DEBUG_LOG_MAX_ENTRIES
import com.github.zly2006.zhihu.util.DEBUG_LOG_VERBOSE_PREFERENCE_KEY
import com.github.zly2006.zhihu.util.DebugLog
import com.github.zly2006.zhihu.util.DebugLogEntry
import com.github.zly2006.zhihu.util.formatFullDateTime

private const val RECENT_LOG_COUNT = 100

const val DEBUG_LOGS_BACK_BUTTON_TAG = "debug_logs_back_button"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugLogScreen() {
    val navigator = LocalNavigator.current
    val settings = rememberSettingsStore()
    val copyText = rememberPlainTextClipboard()
    val userMessages = rememberUserMessageSink()
    val appVersion = rememberAppVersionInfo()
    val titleBarState = rememberAppPageTitleBarScrollState()
    val background = appGroupedPageBackground()
    val entries by DebugLog.entries.collectAsState()
    var verboseLogging by rememberSetting(settings, DEBUG_LOG_VERBOSE_PREFERENCE_KEY, false)
    var confirmClear by remember { mutableStateOf(false) }

    val displayEntries = remember(entries) { entries.asReversed() }

    fun copyLogs(selected: List<DebugLogEntry>) {
        if (selected.isEmpty()) return
        val text = DebugLog.formatForExport(appVersion, platformName, selected)
        try {
            copyText(SettingsStrings.debugLogsClipboardLabel, text)
        } catch (_: Exception) {
            userMessages.showShortMessage(SettingsStrings.debugLogsCopyFailed)
            return
        }
        userMessages.showShortMessage(SettingsStrings.debugLogsCopied(selected.size))
    }

    AppScaffold(
        modifier = Modifier.fillMaxSize().appPageTitleBarScroll(titleBarState),
        containerColor = background,
        topBar = {
            AppPageTitleBar(
                title = SettingsStrings.debugLogs,
                onBack = navigator.onNavigateBack,
                backTag = DEBUG_LOGS_BACK_BUTTON_TAG,
                scrollState = titleBarState,
                colors = TopAppBarDefaults.topAppBarColors().copy(
                    containerColor = background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                actions = {
                    AppIconButton(
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.testTag("debug_logs_copy"),
                        onClick = { copyLogs(entries) },
                    ) {
                        AppIcon(Icons.Default.ContentCopy, SettingsStrings.debugLogsCopy)
                    }
                    AppIconButton(
                        enabled = entries.isNotEmpty(),
                        modifier = Modifier.testTag("debug_logs_clear"),
                        onClick = { confirmClear = true },
                    ) {
                        AppIcon(Icons.Default.DeleteOutline, SettingsStrings.debugLogsClear)
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding,
        ) {
            item(key = "header_spacer") {
                Spacer(Modifier.height(AppDimens.Space16))
            }
            item(key = "controls") {
                SettingsContent {
                    SettingItemGroup {
                        SettingItemWithSwitch(
                            title = { Text(SettingsStrings.debugLogsVerbose) },
                            description = { Text(SettingsStrings.debugLogsVerboseDescription) },
                            checked = verboseLogging,
                            onCheckedChange = { enabled ->
                                verboseLogging = enabled
                                DebugLog.setVerboseEnabled(enabled)
                            },
                            settingKey = DEBUG_LOG_VERBOSE_PREFERENCE_KEY,
                        )
                        SettingItem(
                            title = { Text(SettingsStrings.debugLogsCopyRecent(RECENT_LOG_COUNT)) },
                            description = { Text(SettingsStrings.debugLogsRecentDescription) },
                            icon = { AppIcon(Icons.Default.History, null) },
                            enabled = entries.isNotEmpty(),
                            onClick = { copyLogs(entries.takeLast(RECENT_LOG_COUNT)) },
                        )
                        SettingItem(
                            title = { Text(SettingsStrings.debugLogsCopy) },
                            description = { Text(SettingsStrings.debugLogsSummary(entries.size, DEBUG_LOG_MAX_ENTRIES)) },
                            icon = { AppIcon(Icons.Default.ContentCopy, null) },
                            enabled = entries.isNotEmpty(),
                            onClick = { copyLogs(entries) },
                        )
                    }
                }
            }
            if (displayEntries.isEmpty()) {
                item(key = "empty") {
                    AppEmptyState(
                        title = SettingsStrings.debugLogsEmpty,
                        description = SettingsStrings.debugLogsEmptyDescription,
                        icon = Icons.Default.Description,
                    )
                }
            } else {
                items(displayEntries, key = { it.id }) { entry ->
                    DebugLogEntryRow(entry)
                }
                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(AppDimens.Space16))
                }
            }
        }
    }

    if (confirmClear) {
        AppDialog(
            title = SettingsStrings.debugLogsClearConfirmation,
            summary = SettingsStrings.debugLogsClearWarning,
            confirmText = SettingsStrings.debugLogsClear,
            dismissText = SettingsStrings.cancel,
            destructive = true,
            onDismissRequest = { confirmClear = false },
            onConfirm = {
                confirmClear = false
                DebugLog.clear()
                userMessages.showShortMessage(SettingsStrings.debugLogsCleared)
            },
        )
    }
}

@Composable
private fun DebugLogEntryRow(entry: DebugLogEntry) {
    val levelColor = when (entry.level) {
        AppLogLevel.Error -> MaterialTheme.colorScheme.error
        AppLogLevel.Warn -> MaterialTheme.colorScheme.tertiary
        AppLogLevel.Info -> MaterialTheme.colorScheme.primary
        AppLogLevel.Debug -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space8),
        verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        ) {
            Text(
                text = entry.level.label
                    .first()
                    .toString(),
                color = levelColor,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = entry.tag,
                color = levelColor,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = formatFullDateTime(entry.timestampMillis / 1_000),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        SelectionContainer {
            Text(
                text = entry.message,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

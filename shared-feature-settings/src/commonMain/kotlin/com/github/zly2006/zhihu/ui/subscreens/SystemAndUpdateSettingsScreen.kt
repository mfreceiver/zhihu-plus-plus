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

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.runtime.platform.rememberAppVersionInfo
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSettingsPage
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingItemSelect
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.ui.rememberSetting
import com.github.zly2006.zhihu.ui.state.rememberVisitViewModelStoreOwner
import com.github.zly2006.zhihu.updater.UpdateCheckResult
import com.github.zly2006.zhihu.updater.compareReleaseVersion
import com.github.zly2006.zhihu.updater.createUpdateCheckHttpClient
import com.github.zly2006.zhihu.updater.fetchLatestRelease
import com.github.zly2006.zhihu.util.ContinuousUsageReminderPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

const val SYSTEM_AND_UPDATE_SETTINGS_BACK_BUTTON_TAG = "system_and_update_settings_back_button"

internal const val CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY = "continuousUsageReminderIntervalMinutes"

private sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState

    data object Checking : UpdateCheckUiState

    data object UpToDate : UpdateCheckUiState

    data class Available(
        val tagName: String,
        val releaseUrl: String,
    ) : UpdateCheckUiState

    data object Failed : UpdateCheckUiState
}

private class UpdateCheckViewModel(private val versionName: String) : ViewModel() {
    var updateState by mutableStateOf<UpdateCheckUiState>(UpdateCheckUiState.Idle)
        private set

    fun checkForUpdates() {
        if (updateState == UpdateCheckUiState.Checking) return
        updateState = UpdateCheckUiState.Checking
        viewModelScope.launch {
            updateState = try {
                val client = createUpdateCheckHttpClient()
                val release = try {
                    fetchLatestRelease(client)
                } finally {
                    client.close()
                }
                when (val result = compareReleaseVersion(versionName, release)) {
                    UpdateCheckResult.UpToDate -> UpdateCheckUiState.UpToDate
                    is UpdateCheckResult.UpdateAvailable -> UpdateCheckUiState.Available(result.tagName, result.releaseUrl)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                UpdateCheckUiState.Failed
            }
        }
    }
}

@Composable
fun SystemAndUpdateSettingsScreen(
    setting: String? = null,
    checkOnOpen: Boolean = false,
) {
    val settings = rememberSettingsStore()
    val openWebUrl = rememberWebViewUrlOpener()
    val rawVersionInfo = rememberAppVersionInfo()
    val versionName = rawVersionInfo.substringBefore(' ')
    val currentVersion = "$rawVersionInfo · ${SettingsStrings.liteEdition}"
    val updateCheck = viewModel(viewModelStoreOwner = rememberVisitViewModelStoreOwner()) {
        UpdateCheckViewModel(versionName).apply {
            if (checkOnOpen) checkForUpdates()
        }
    }
    val updateState = updateCheck.updateState

    AppSettingsPage(
        title = SettingsStrings.systemUpdates,
        onBack = LocalNavigator.current.onNavigateBack,
        backTag = SYSTEM_AND_UPDATE_SETTINGS_BACK_BUTTON_TAG,
        highlightedKey = setting.orEmpty(),
    ) {
        // 轻量检查更新：仅调用 GitHub releases/latest 比对版本并跳转发布页，不下载、不安装。
        SettingItemGroup {
            SettingItem(
                settingKey = "systemUpdate",
                title = { Text(SettingsStrings.appName) },
                description = { Text(SettingsStrings.currentVersion(currentVersion)) },
                icon = { AppIcon(Icons.Default.SystemUpdate, null) },
            )
            val description = when (val state = updateState) {
                UpdateCheckUiState.Idle -> SettingsStrings.updateCheckDescription
                UpdateCheckUiState.Checking -> SettingsStrings.checkingUpdates
                UpdateCheckUiState.UpToDate -> SettingsStrings.alreadyLatest
                is UpdateCheckUiState.Available -> SettingsStrings.updateAvailableVersion(state.tagName)
                UpdateCheckUiState.Failed -> SettingsStrings.updateCheckRetry
            }
            SettingItem(
                title = { Text(SettingsStrings.checkUpdates) },
                description = { Text(description) },
                icon = { AppIcon(Icons.Default.Refresh, null) },
                endAction = when (updateState) {
                    UpdateCheckUiState.Checking -> {
                        { AppSpinner(size = AppDimens.InlineSpinnerSize) }
                    }

                    is UpdateCheckUiState.Available -> {
                        { AppIcon(Icons.Default.ArrowOutward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }

                    else -> {
                        null
                    }
                },
                enabled = updateState != UpdateCheckUiState.Checking,
                onClick = {
                    when (val state = updateState) {
                        is UpdateCheckUiState.Available -> openWebUrl(state.releaseUrl)
                        UpdateCheckUiState.Checking -> Unit
                        UpdateCheckUiState.Idle, UpdateCheckUiState.UpToDate, UpdateCheckUiState.Failed -> updateCheck.checkForUpdates()
                    }
                },
            )
        }

        var reminderIntervalMinutes by rememberSetting(settings, CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY, 0)
        val reminderOptions = listOf(
            0 to SettingsStrings.off,
            15 to SettingsStrings.reminderQuarterHour,
            30 to SettingsStrings.reminderHalfHour,
            60 to SettingsStrings.reminderHourly,
        )
        val normalizedReminderMinutes = ContinuousUsageReminderPolicy.normalizeIntervalMinutes(reminderIntervalMinutes)
        SettingItemGroup(title = SettingsStrings.digitalWellbeing) {
            SettingItemSelect(
                title = { Text(SettingsStrings.usageReminder) },
                description = { Text(SettingsStrings.usageReminderDescription) },
                options = reminderOptions.map { it.second },
                selectedIndex = reminderOptions.indexOfFirst { it.first == normalizedReminderMinutes },
                onSelect = { index -> reminderIntervalMinutes = reminderOptions[index].first },
                settingKey = CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY,
            )
        }
    }
}

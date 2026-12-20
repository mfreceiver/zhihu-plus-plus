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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.runtime.platform.rememberAppVersionInfo
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSettingsPage
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingItemSelect
import com.github.zly2006.zhihu.ui.rememberSetting
import com.github.zly2006.zhihu.util.ContinuousUsageReminderPolicy

const val SYSTEM_AND_UPDATE_SETTINGS_BACK_BUTTON_TAG = "system_and_update_settings_back_button"

internal const val CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY = "continuousUsageReminderIntervalMinutes"

@Composable
fun SystemAndUpdateSettingsScreen(
    setting: String? = null,
) {
    val settings = rememberSettingsStore()
    val currentVersion = "${rememberAppVersionInfo()} · ${SettingsStrings.liteEdition}"

    AppSettingsPage(
        title = SettingsStrings.systemUpdates,
        onBack = LocalNavigator.current.onNavigateBack,
        backTag = SYSTEM_AND_UPDATE_SETTINGS_BACK_BUTTON_TAG,
        highlightedKey = setting.orEmpty(),
    ) {
        // 本仓库不提供应用内更新：只展示当前版本，不检查、下载或安装新版本。
        SettingItemGroup {
            SettingItem(
                settingKey = "systemUpdate",
                title = { Text(SettingsStrings.appName) },
                description = { Text(SettingsStrings.currentVersion(currentVersion)) },
                icon = { AppIcon(Icons.Default.SystemUpdate, null) },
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

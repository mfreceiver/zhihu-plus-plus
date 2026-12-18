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
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.github.zly2006.zhihu.data.AIGC_MARKING_ENABLED_PREFERENCE_KEY
import com.github.zly2006.zhihu.i18n.SettingsStrings
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.runtime.platform.rememberAppVersionInfo
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSettingsPage
import com.github.zly2006.zhihu.ui.components.SettingItem
import com.github.zly2006.zhihu.ui.components.SettingItemGroup
import com.github.zly2006.zhihu.ui.components.SettingItemSelect
import com.github.zly2006.zhihu.ui.components.SettingItemWithSwitch
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.ui.rememberSetting
import com.github.zly2006.zhihu.util.ContinuousUsageReminderPolicy
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.ic_discord_24dp
import zhihu.uicomponents.generated.resources.ic_github_24dp
import zhihu.uicomponents.generated.resources.ic_telegram_24dp

const val SYSTEM_AND_UPDATE_SETTINGS_BACK_BUTTON_TAG = "system_and_update_settings_back_button"

internal const val CONTINUOUS_USAGE_REMINDER_INTERVAL_MINUTES_KEY = "continuousUsageReminderIntervalMinutes"
const val SYSTEM_SETTINGS_AIGC_MARKING_TAG = "system_settings_aigc_marking"

@Composable
fun SystemAndUpdateSettingsScreen(
    setting: String? = null,
) {
    val settings = rememberSettingsStore()
    val openWebUrl = rememberWebViewUrlOpener()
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

        var allowTelemetry by rememberSetting(settings, "allowTelemetry", true)
        var aigcMarkingEnabled by rememberSetting(settings, AIGC_MARKING_ENABLED_PREFERENCE_KEY, false)
        SettingItemGroup(title = SettingsStrings.privacy) {
            SettingItemWithSwitch(
                title = { Text(SettingsStrings.allowTelemetry) },
                description = { Text(SettingsStrings.telemetryDescription) },
                checked = allowTelemetry,
                onCheckedChange = { allowTelemetry = it },
                settingKey = "allowTelemetry",
            )
            SettingItemWithSwitch(
                modifier = Modifier.testTag(SYSTEM_SETTINGS_AIGC_MARKING_TAG),
                title = { Text(SettingsStrings.aigcMarking) },
                description = {
                    Text(SettingsStrings.aigcMarkingDescription)
                },
                checked = aigcMarkingEnabled,
                onCheckedChange = { aigcMarkingEnabled = it },
                settingKey = AIGC_MARKING_ENABLED_PREFERENCE_KEY,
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

        SettingItemGroup(
            title = SettingsStrings.community,
            footer = { Text(SettingsStrings.communityFooter) },
        ) {
            CommunityLinkRow(SettingsStrings.discordChannel, SettingsStrings.discordChannelDescription, Res.drawable.ic_discord_24dp) {
                openWebUrl("https://discord.gg/YCPFZV5XSA")
            }
            CommunityLinkRow(SettingsStrings.telegramGroup, SettingsStrings.telegramGroupDescription, Res.drawable.ic_telegram_24dp) {
                openWebUrl("https://t.me/+_A1Yto6EpyIyODA1")
            }
            CommunityLinkRow("GitHub issue", SettingsStrings.githubFeedbackDescription, Res.drawable.ic_github_24dp) {
                openWebUrl("https://github.com/zly2006/zhihu-plus-plus/issues")
            }
        }
    }
}

@Composable
private fun CommunityLinkRow(
    title: String,
    description: String,
    icon: DrawableResource,
    onClick: () -> Unit,
) {
    SettingItem(
        title = { Text(title) },
        description = { Text(description) },
        icon = { Icon(painterResource(icon), null) },
        endAction = { AppIcon(Icons.Default.ArrowOutward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = onClick,
    )
}

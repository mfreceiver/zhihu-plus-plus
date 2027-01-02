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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.readingDestinationOrNull
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.navigation.AppNavEntry
import com.github.zly2006.zhihu.ui.navigation.AppNavHost

/** 分栏尺寸由主壳持有；导航历史由单一导航栈持有。 */
@Stable
internal class ZhihuMainPaneState(
    initialListPaneRatio: Float,
) {
    var navigationRailWidth by mutableStateOf(0.dp)
    var savedListPaneRatio by mutableFloatStateOf(initialListPaneRatio)
    var previewListPaneRatio by mutableStateOf<Float?>(null)
    val listPaneRatio: Float get() = previewListPaneRatio ?: savedListPaneRatio
}

@Composable
internal fun rememberZhihuMainPaneState(settings: SettingsStore): ZhihuMainPaneState {
    fun savedRatio() = settings.getFloat(LANDSCAPE_LIST_PANE_RATIO_KEY, DEFAULT_LIST_PANE_RATIO)

    val state = remember(settings) { ZhihuMainPaneState(savedRatio()) }
    DisposableEffect(state) {
        val subscription = settings.observeKeyChanges { key ->
            if (key == LANDSCAPE_LIST_PANE_RATIO_KEY) state.savedListPaneRatio = savedRatio()
        }
        state.savedListPaneRatio = savedRatio()
        onDispose(subscription::close)
    }
    return state
}

/** 当前栈及退栈后的投影，共用同一窗口约束。 */
@Immutable
internal data class ZhihuMainPaneLayout(
    val projection: ZhihuPaneProjection,
    val backProjection: ZhihuPaneProjection,
    val currentEntry: AppNavEntry,
    val sideRailEligible: Boolean,
    val minimumListWidth: Dp,
    val minimumDetailWidth: Dp,
    val isLargeLandscape: Boolean,
) {
    val hasSplitPanes: Boolean get() = projection.left != null
    val listSelection: NavDestination?
        get() = if (hasSplitPanes) projection.right?.destination.readingDestinationOrNull() else null
    val showMainNavigation: Boolean get() = currentEntry.destination == MainTabs
    val isMainTabsPaneVisible: Boolean get() = projection.activeEntries.any { it.destination == MainTabs }
    val isOnArticle: Boolean get() = projection.activeEntries.any { it.destination is Article }
    val useSideRail: Boolean get() = sideRailEligible && isMainTabsPaneVisible
}

@Composable
internal fun zhihuMainPaneLayout(
    navHost: AppNavHost,
    paneState: ZhihuMainPaneState,
    containerWidth: Dp,
    containerHeight: Dp,
    showMainNavigationBar: Boolean,
    floatingBottomBar: Boolean,
    enableLandscapeListDetail: Boolean,
    isListDetailCapable: Boolean,
    landscapeListDetailEnabled: Boolean,
): ZhihuMainPaneLayout {
    val entries = navHost.pageEntries.toList()
    val currentEntry = entries.last()
    val sideRailEligible = containerWidth >= 600.dp && containerWidth > containerHeight && showMainNavigationBar && !floatingBottomBar
    val paneFontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val wideProjection = projectZhihuPanes(entries, isLargeLandscape = true)
    val sideRailWidth = if (sideRailEligible && wideProjection.activeEntries.any { it.destination == MainTabs }) {
        paneState.navigationRailWidth
    } else {
        0.dp
    }
    val minimumListWidth = minimumListContentWidth(paneFontScale) + sideRailWidth
    val minimumDetailWidth = MIN_DETAIL_PANE_WIDTH * paneFontScale
    val isLargeLandscape = canShowLandscapeListDetail(
        enabled = enableLandscapeListDetail,
        deviceSupportsListDetail = isListDetailCapable,
        preferenceEnabled = landscapeListDetailEnabled,
        width = containerWidth,
        height = containerHeight,
        minimumListWidth = minimumListWidth,
        minimumDetailWidth = minimumDetailWidth,
    )
    val projection = projectZhihuPanes(entries, isLargeLandscape)
    return ZhihuMainPaneLayout(
        projection = projection,
        backProjection = if (entries.size > 1) projectZhihuPanes(entries.dropLast(1), isLargeLandscape) else projection,
        currentEntry = currentEntry,
        sideRailEligible = sideRailEligible,
        minimumListWidth = minimumListWidth,
        minimumDetailWidth = minimumDetailWidth,
        isLargeLandscape = isLargeLandscape,
    )
}

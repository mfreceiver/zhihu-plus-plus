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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingPlayerController
import com.github.zly2006.zhihu.reading.ReadingPlayerState
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.saveReadingPlaybackSpeed

/** 朗读播放器浮层跨重组保留的界面状态。 */
@Stable
internal class ZhihuMainReadingPlayerUiState(
    initialItem: ReadingQueueItem?,
) {
    var showQueue by mutableStateOf(false)
    var isExpandedByUser by mutableStateOf(false)
    var heightPx by mutableIntStateOf(0)
    val overlayOffsetState = ReadingPlayerOverlayOffsetState()
    val bottomBarHeightReaders = mutableStateMapOf<String, () -> Dp>()
    var previousItem by mutableStateOf(initialItem)
}

@Composable
internal fun rememberZhihuMainReadingPlayerUiState(readingPlayerState: ReadingPlayerState): ZhihuMainReadingPlayerUiState =
    remember { ZhihuMainReadingPlayerUiState(readingPlayerState.currentItem) }

/** 会话结束、队列切到另一项、换页时同步浮层状态。 */
@Composable
internal fun ZhihuMainReadingPlayerEffects(
    ui: ZhihuMainReadingPlayerUiState,
    readingPlayerState: ReadingPlayerState,
    currentDestination: NavDestination?,
    isOnArticle: Boolean,
    autoFollowBlocked: Boolean,
    isReadingItemVisible: (ReadingQueueItem) -> Boolean,
    onOpenReadingDestination: (NavDestination, ReadingQueueItem) -> Unit,
) {
    LaunchedEffect(readingPlayerState.hasSession) {
        if (!readingPlayerState.hasSession) {
            ui.showQueue = false
            ui.isExpandedByUser = false
            ui.overlayOffsetState.resetOffset()
        }
    }
    val currentOpenReadingDestination by rememberUpdatedState(onOpenReadingDestination)
    val currentReadingPlayerState by rememberUpdatedState(readingPlayerState)
    val currentAutoFollowBlocked by rememberUpdatedState(autoFollowBlocked)
    LaunchedEffect(readingPlayerState.currentItem?.key) {
        val currentItem = readingPlayerState.currentItem
        val previousItem = ui.previousItem
        ui.previousItem = currentItem
        if (currentItem != null && previousItem != null && previousItem.key != currentItem.key &&
            !autoFollowBlocked && !ui.showQueue && isReadingItemVisible(previousItem)
        ) {
            // 等待布局约束更新，再由路由器核对上一项仍然可见。
            withFrameNanos { }
            withFrameNanos { }
            if (!currentAutoFollowBlocked && !ui.showQueue && currentReadingPlayerState.currentItem?.key == currentItem.key) {
                currentOpenReadingDestination(currentItem.toDestination(currentReadingPlayerState.sourceId), previousItem)
            }
        }
    }

    LaunchedEffect(currentDestination) {
        ui.isExpandedByUser = false
        if (!isOnArticle) ui.overlayOffsetState.clearRoute()
    }
    var wasOnArticle by remember { mutableStateOf(false) }
    if (!isOnArticle && wasOnArticle) {
        LeaveImmersiveModeCleanup()
    }
    SideEffect {
        wasOnArticle = isOnArticle
    }
}

/** 展开条由 [modifier] 摆放；紧凑条只在未保存位置时避让当前底栏。 */
@Composable
internal fun ZhihuMainReadingPlayerBar(
    modifier: Modifier,
    compactBottomBarHeight: Dp,
    ui: ZhihuMainReadingPlayerUiState,
    readingPlayer: ReadingPlayerController,
    readingPlayerState: ReadingPlayerState,
    settings: SettingsStore,
    isExpanded: Boolean,
    isOnReadingDetail: Boolean,
    onOpenCurrent: () -> Unit,
    isViewingCurrentItem: Boolean,
) {
    ZhihuMainReadingPlayerOverlay(
        modifier = modifier,
        compactBottomBarHeight = compactBottomBarHeight,
        isReadingPlayerExpanded = isExpanded,
        readingPlayerState = readingPlayerState,
        onPrevious = readingPlayer::playPrevious,
        onTogglePlayPause = readingPlayer::togglePlayPause,
        onNext = readingPlayer::playNext,
        onStop = readingPlayer::stop,
        onOpenQueue = { ui.showQueue = true },
        onOpenCurrent = if (isViewingCurrentItem) {
            null
        } else {
            {
                ui.showQueue = false
                ui.isExpandedByUser = false
                onOpenCurrent()
            }
        },
        onPlaybackSpeedChange = { speed ->
            saveReadingPlaybackSpeed(settings, speed)
            readingPlayer.setPlaybackSpeed(speed)
        },
        onBackgroundInteraction = {
            if (!isOnReadingDetail) ui.isExpandedByUser = false
        },
        onHeightChange = { ui.heightPx = it },
        readingPlayerOverlayOffsetState = ui.overlayOffsetState,
        onExpand = { ui.isExpandedByUser = true },
    )
}

/** 朗读队列面板；点某一项时切到它并打开对应内容。 */
@Composable
internal fun ZhihuMainReadingQueueSheet(
    ui: ZhihuMainReadingPlayerUiState,
    readingPlayer: ReadingPlayerController,
    readingPlayerState: ReadingPlayerState,
    isOnReadingDetail: Boolean,
    onOpenDestination: (NavDestination) -> Unit,
    onOpenSettings: () -> Unit,
) {
    ZhihuMainReadingQueue(
        visible = ui.showQueue,
        readingPlayerState = readingPlayerState,
        onDismissRequest = {
            ui.showQueue = false
            if (!isOnReadingDetail) ui.isExpandedByUser = false
        },
        onItemClick = { index, item ->
            ui.previousItem = item
            if (index != readingPlayer.state.value.currentIndex) {
                readingPlayer.playAt(index)
            }
            ui.showQueue = false
            ui.isExpandedByUser = false
            onOpenDestination(item.toDestination(readingPlayer.state.value.sourceId))
        },
        onOpenSettings = {
            ui.showQueue = false
            ui.isExpandedByUser = false
            onOpenSettings()
        },
    )
}

/** 朗读队列的内容类型和 ID 共同确定匹配的页面。 */
internal fun NavDestination.matchesReadingItem(item: ReadingQueueItem): Boolean = when (this) {
    is Article -> {
        id == item.id && when (type) {
            ArticleType.Answer -> item.contentType == ReadingContentType.Answer
            ArticleType.Article -> item.contentType == ReadingContentType.Article
        }
    }

    is Pin -> {
        id == item.id && item.contentType == ReadingContentType.Pin
    }

    is Question -> {
        questionId == item.id && item.contentType == ReadingContentType.Question
    }

    else -> {
        false
    }
}

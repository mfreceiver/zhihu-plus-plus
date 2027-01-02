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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.ReadingPlayerController
import com.github.zly2006.zhihu.reading.ReadingPreferences
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingQueueSourceRegistry
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPageTitleBarScrollState
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.util.displayTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun PinScreenTopBar(
    pin: Pin,
    pinContent: DataHolder.Pin?,
    scrollState: AppPageTitleBarScrollState,
    onBack: () -> Unit,
    onTitleDoubleClick: () -> Unit,
    readingItem: ReadingQueueItem?,
    isCurrentReadingItem: Boolean,
    readingEnabled: Boolean,
    readingStatus: ReadingPlaybackStatus,
    isActivelyPlaying: Boolean,
    readingPlayer: ReadingPlayerController?,
    coroutineScope: CoroutineScope,
    readingPreferences: ReadingPreferences,
    readingPlaybackSpeed: Float,
    openedAnswerIdsProvider: suspend (List<Long>) -> Set<Long>,
    onSearchClick: (() -> Unit)?,
    onExportClick: () -> Unit,
    onShareClick: () -> Unit,
) {
    AppPageTitleBar(
        title = pinContent?.displayTitle ?: ContentStrings.pin,
        modifier = Modifier.fillMaxWidth(),
        scrollState = scrollState,
        onBack = onBack,
        backTag = PIN_SCREEN_BACK_BUTTON_TAG,
        multilineTitle = true,
        onTitleDoubleClick = onTitleDoubleClick,
        actions = {
            if (onSearchClick != null) {
                AppIconButton(onClick = onSearchClick, modifier = Modifier.testTag("pin_search")) {
                    AppIcon(Icons.Default.Search, ContentStrings.searchContent, tint = appPageActionColor())
                }
            }
            if (pinContent != null) {
                AppIconButton(onClick = onExportClick, modifier = Modifier.testTag("pin_export")) {
                    AppIcon(Icons.Default.GetApp, ContentStrings.exportContent, tint = appPageActionColor())
                }
            }
            AppIconButton(
                onClick = onShareClick,
                modifier = Modifier.testTag(PIN_SCREEN_SHARE_BUTTON_TAG),
            ) {
                AppIcon(Icons.Default.Share, contentDescription = ContentStrings.share)
            }
        },
    )
}

@Composable
private fun PinScreenReadingButton(
    onClick: () -> Unit,
    enabled: Boolean,
    isCurrentReadingItem: Boolean,
    readingStatus: ReadingPlaybackStatus,
    isActivelyPlaying: Boolean,
) {
    AppIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(PIN_SCREEN_READING_BUTTON_TAG),
    ) {
        when {
            isCurrentReadingItem &&
                readingStatus in setOf(
                    ReadingPlaybackStatus.Initializing,
                    ReadingPlaybackStatus.Loading,
                ) -> {
                AppSpinner(modifier = Modifier, size = 22.dp)
            }

            isCurrentReadingItem && isActivelyPlaying -> {
                AppIcon(
                    Icons.Default.Pause,
                    contentDescription = ContentStrings.pauseReading,
                )
            }

            else -> {
                AppIcon(
                    Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (isCurrentReadingItem) ContentStrings.resumeReading else ContentStrings.startContinuousReading,
                )
            }
        }
    }
}

@Composable
internal fun PinActionBar(
    isLiked: Boolean,
    likeCount: Int,
    commentCount: Int,
    onLikeClick: () -> Unit,
    likeChanging: Boolean,
    onCommentClick: () -> Unit,
) {
    ContentActionDock(
        tag = "pin_action_dock",
        reactionTag = PIN_SCREEN_LIKE_BUTTON_TAG,
        reactionCount = likeCount,
        reactionSelected = isLiked,
        reactionEnabled = !likeChanging,
        reactionLabel = if (isLiked) ContentStrings.unlike else ContentStrings.like,
        reactionStateDescription = if (isLiked) ContentStrings.liked else ContentStrings.notLiked,
        onReaction = onLikeClick,
        commentsTag = PIN_SCREEN_COMMENT_BUTTON_TAG,
        commentCount = commentCount,
        onComments = onCommentClick,
        reactionPending = likeChanging,
        playerPadding = LocalReadingPlayerOverlayPadding.current,
    )
}

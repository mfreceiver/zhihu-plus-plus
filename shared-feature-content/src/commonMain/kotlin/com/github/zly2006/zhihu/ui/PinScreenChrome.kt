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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.navigation.Pin
import com.github.zly2006.zhihu.ui.components.AppPageTitleBar
import com.github.zly2006.zhihu.ui.components.AppPageTitleBarScrollState
import com.github.zly2006.zhihu.util.displayTitle

@Composable
internal fun PinScreenTopBar(
    pinContent: DataHolder.Pin?,
    scrollState: AppPageTitleBarScrollState,
    onBack: () -> Unit,
    onTitleDoubleClick: () -> Unit,
    onSearchClick: (() -> Unit)?,
    onMoreClick: () -> Unit,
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
            ContentTopBarActions(
                searchTag = "pin_search",
                actionsTag = "pin_actions_button",
                onSearchClick = onSearchClick,
                onMoreClick = onMoreClick,
            )
        },
    )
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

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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.VoteUpState
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppBottomActionBar
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppFloatingToolbar
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTooltip
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.ui.subscreens.FLOATING_BOTTOM_BAR_PREFERENCE_KEY
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import org.jetbrains.compose.resources.painterResource
import zhihu.uicomponents.generated.resources.Res
import zhihu.uicomponents.generated.resources.ic_vote_down_24dp
import zhihu.uicomponents.generated.resources.ic_vote_up_24dp

/** 计数和纯图标动作共用同一触区、选中轮廓和操作标签。 */
@Composable
private fun DockActionButton(
    tag: String,
    label: String,
    onClick: () -> Unit,
    contentColor: Color,
    containerColor: Color = Color.Transparent,
    count: Int? = null,
    active: Boolean? = null,
    state: String? = null,
    enabled: Boolean = true,
    pending: Boolean = false,
    icon: @Composable () -> Unit,
) {
    val size = AppDimens.TouchTarget
    val bounds = if (count == null) Modifier.size(size) else Modifier.widthIn(min = size).height(size)
    AppTooltip(label, above = true) {
        AppButton(
            onClick = onClick,
            enabled = enabled,
            modifier = bounds.testTag(tag).semantics {
                contentDescription = label
                if (active != null) selected = active
                if (state != null) stateDescription = state
                onClick(label = label, action = null)
            },
            shape = CircleShape,
            containerColor = containerColor,
            contentColor = contentColor,
            contentPadding = PaddingValues(horizontal = if (count == null) 0.dp else AppDimens.Space12),
        ) {
            Box(Modifier.size(AppDimens.IconSizeMedium), contentAlignment = Alignment.Center) {
                if (pending) {
                    AppSpinner(size = AppDimens.IconSizeCompact, color = LocalContentColor.current)
                } else {
                    icon()
                }
            }
            if (count != null) {
                Spacer(Modifier.width(AppDimens.Space4))
                Text(formatCompactCount(count), style = LocalAppSkinTokens.current.footnote1, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** 回答与想法共用两个计数动作和浮栏布局；只有实际支持的附加动作才进同一行。 */
@Composable
internal fun ContentActionDock(
    tag: String,
    reactionTag: String,
    reactionCount: Int,
    reactionSelected: Boolean,
    reactionEnabled: Boolean,
    reactionLabel: String,
    reactionStateDescription: String,
    onReaction: () -> Unit,
    commentsTag: String,
    commentCount: Int,
    onComments: () -> Unit,
    reactionPending: Boolean = false,
    playerPadding: Dp = 0.dp,
    aboveDock: @Composable ColumnScope.() -> Unit = {},
    moreActions: @Composable (Color) -> Unit = {},
) {
    val tokens = LocalAppSkinTokens.current
    val settings = rememberSettingsStore()
    val floating by rememberObservedSetting(settings, FLOATING_BOTTOM_BAR_PREFERENCE_KEY) {
        getBoolean(FLOATING_BOTTOM_BAR_PREFERENCE_KEY, false)
    }
    val miuix = settingSkinIsMiuix()
    val actionColor = if (miuix) tokens.onSurface else tokens.onSurfaceVariantSummary
    val dockItems: @Composable RowScope.() -> Unit = {
        DockActionButton(
            tag = reactionTag,
            label = reactionLabel,
            onClick = onReaction,
            contentColor = if (reactionSelected) tokens.onPrimary else actionColor,
            containerColor = if (reactionSelected) tokens.primary else Color.Transparent,
            count = reactionCount,
            active = reactionSelected,
            state = if (reactionPending) "$reactionStateDescription · ${ContentStrings.submittingEllipsis}" else reactionStateDescription,
            enabled = reactionEnabled,
            pending = reactionPending,
        ) {
            Icon(painterResource(Res.drawable.ic_vote_up_24dp), contentDescription = null)
        }
        DockActionButton(
            tag = commentsTag,
            label = ContentStrings.comments,
            onClick = onComments,
            contentColor = actionColor,
            count = commentCount,
        ) {
            AppIcon(Icons.AutoMirrored.Filled.Comment, contentDescription = null)
        }
        moreActions(actionColor)
    }
    if (floating) {
        Column(
            modifier = Modifier
                .padding(bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + AppDimens.Space16 + playerPadding)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = AppDimens.PageHorizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            aboveDock()
            AppFloatingToolbar(modifier = Modifier.testTag(tag)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                    verticalAlignment = Alignment.CenterVertically,
                    content = dockItems,
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = playerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            aboveDock()
            AppBottomActionBar(modifier = Modifier.testTag(tag)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        content = dockItems,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArticleActionBar(
    viewModel: ArticleViewModel,
    onVote: (VoteUpState) -> Unit,
    onShowComments: () -> Unit,
    onShowCollectionDialog: () -> Unit,
) {
    val tokens = LocalAppSkinTokens.current
    val upvoted = viewModel.voteUpState == VoteUpState.Up
    val downvoted = viewModel.voteUpState == VoteUpState.Down
    val downvoteLabel = if (downvoted) ContentStrings.cancelDownvote else ContentStrings.downvote
    ContentActionDock(
        tag = "article_action_dock",
        reactionTag = "article_vote_up",
        reactionCount = viewModel.voteUpCount,
        reactionSelected = upvoted,
        reactionEnabled = true,
        reactionLabel = if (upvoted) ContentStrings.cancelUpvote else ContentStrings.upvote,
        reactionStateDescription = if (upvoted) ContentStrings.upvoted else ContentStrings.notUpvoted,
        onReaction = { onVote(if (viewModel.voteUpState == VoteUpState.Up) VoteUpState.Neutral else VoteUpState.Up) },
        commentsTag = "article_comments",
        commentCount = viewModel.commentCount,
        onComments = onShowComments,
        moreActions = { actionContentColor ->
            DockActionButton(
                tag = "article_collection",
                label = ContentStrings.manageCollections,
                onClick = onShowCollectionDialog,
                active = viewModel.isFavorited,
                state = if (viewModel.isFavorited) ContentStrings.saved else ContentStrings.notSaved,
                containerColor = if (viewModel.isFavorited) tokens.primary.copy(alpha = 0.14f) else Color.Transparent,
                contentColor = if (viewModel.isFavorited) tokens.primary else actionContentColor,
            ) {
                AppIcon(if (viewModel.isFavorited) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = null)
            }
            DockActionButton(
                tag = "article_vote_down",
                label = downvoteLabel,
                onClick = { onVote(if (viewModel.voteUpState == VoteUpState.Down) VoteUpState.Neutral else VoteUpState.Down) },
                active = downvoted,
                state = if (downvoted) ContentStrings.downvoted else ContentStrings.notDownvoted,
                containerColor = if (downvoted) tokens.secondaryVariant else Color.Transparent,
                contentColor = if (downvoted) tokens.onSecondaryVariant else actionContentColor,
            ) {
                Icon(painterResource(Res.drawable.ic_vote_down_24dp), contentDescription = null)
            }
        },
    )
}

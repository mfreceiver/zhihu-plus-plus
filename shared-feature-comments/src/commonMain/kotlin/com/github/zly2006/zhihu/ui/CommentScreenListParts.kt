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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.navigation.SegmentCommentHolder
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.AppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.AppSelectionDropdownMenu
import com.github.zly2006.zhihu.ui.components.AppSelectionOption
import com.github.zly2006.zhihu.ui.components.AppTabRow
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.FeedItemSurface
import com.github.zly2006.zhihu.ui.components.RecordedVoiceComment
import com.github.zly2006.zhihu.ui.components.VoiceCommentPlayer
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.ui.components.settingSkinIsMiuix
import com.github.zly2006.zhihu.viewmodel.CommentItem
import com.github.zly2006.zhihu.viewmodel.PaginationEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.BaseCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel

@Composable
internal fun CommentScreenHeader(
    commentTitle: String,
    skin: AppSkinTokens,
    loadedCount: Int,
    sortOrder: CommentSortOrder?,
    onDismiss: (() -> Unit)?,
    onSelectSort: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.PageHorizontalPadding, vertical = AppDimens.Space12),
        horizontalArrangement = if (settingSkinIsMiuix()) Arrangement.spacedBy(AppDimens.Space8) else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = commentTitle,
                style = skin.title2,
                fontWeight = FontWeight.SemiBold,
                color = skin.onSurface,
                modifier = Modifier.testTag(COMMENT_HEADER_TAG),
            )
            Text(
                text = CommentsStrings.loadedCount(loadedCount),
                style = skin.footnote2,
                color = skin.onSurfaceVariantSummary,
                modifier = Modifier.testTag(COMMENT_LOADED_COUNT_TAG),
            )
        }
        if (sortOrder != null) {
            var sortMenuExpanded by remember(sortOrder) { mutableStateOf(false) }
            val options = listOf(CommentsStrings.sortTop, CommentsStrings.sortNewest)
            val selectedIndex = if (sortOrder == CommentSortOrder.SCORE) 0 else 1
            val selectSort: (Int) -> Unit = { index ->
                sortMenuExpanded = false
                onSelectSort(index)
            }
            Box {
                AppIconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier
                        .testTag(COMMENT_SORT_BUTTON_TAG)
                        .semantics { stateDescription = options[selectedIndex] },
                    compact = true,
                ) {
                    AppIcon(
                        Icons.AutoMirrored.Filled.Sort,
                        contentDescription = CommentsStrings.sort,
                        modifier = Modifier.size(AppDimens.IconSizeCompact),
                        tint = appPageActionColor(),
                    )
                }
                AppSelectionDropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                    options = listOf(
                        AppSelectionOption(options[0], COMMENT_SORT_SCORE_TAG),
                        AppSelectionOption(options[1], COMMENT_SORT_TIME_TAG),
                    ),
                    selectedIndex = selectedIndex,
                    onSelect = selectSort,
                    renderInRootScaffold = false,
                )
            }
        }
        if (onDismiss != null) {
            AppIconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(COMMENT_CLOSE_BUTTON_TAG),
                compact = true,
            ) {
                AppIcon(
                    Icons.Filled.Close,
                    contentDescription = CommentsStrings.closePanel(commentTitle),
                    modifier = Modifier.size(AppDimens.IconSizeCompact),
                    tint = appPageActionColor(),
                )
            }
        }
    }
}

internal enum class CommentPanelTab(
    val tag: String,
) {
    Normal("comment_tab_normal"),
    Sentence("comment_tab_sentence"),
    Forward("comment_tab_forward"),
    ;

    val label: String
        get() = when (this) {
            Normal -> CommentsStrings.normalComments
            Sentence -> CommentsStrings.sentenceComments
            Forward -> CommentsStrings.forwards
        }
}

@Composable
internal fun CommentScreenTabs(
    selected: CommentPanelTab,
    hasSentences: Boolean,
    hasForwards: Boolean,
    normalCount: Int?,
    sentenceCount: Int?,
    sentenceLowerBound: Int,
    forwardCount: Int?,
    onSelect: (CommentPanelTab) -> Unit,
) {
    val tabs = CommentPanelTab.entries.filter { tab ->
        (tab != CommentPanelTab.Sentence || hasSentences) && (tab != CommentPanelTab.Forward || hasForwards)
    }
    val labels = tabs.map { tab ->
        val count = when (tab) {
            CommentPanelTab.Normal -> normalCount
            CommentPanelTab.Sentence -> sentenceCount
            CommentPanelTab.Forward -> forwardCount
        }
        when {
            tab == CommentPanelTab.Sentence && sentenceLowerBound > (count ?: 0) -> "${tab.label} ≥$sentenceLowerBound"
            count != null && (count > 0 || (count == 0 && tab == CommentPanelTab.Sentence)) -> "${tab.label} $count"
            else -> tab.label
        }
    }
    val isMaterial = !settingSkinIsMiuix()
    AppTabRow(
        titles = labels,
        selectedIndex = tabs.indexOf(selected).coerceAtLeast(0),
        onSelect = { onSelect(tabs[it]) },
        modifier = Modifier.fillMaxWidth().testTag("comment_tabs"),
        scrollable = isMaterial,
        secondary = isMaterial,
        testTags = tabs.map { it.tag },
    )
}

@Composable
internal fun CommentScreenRow(
    commentItem: CommentItem,
    readOnly: Boolean,
    isThreadHeader: Boolean = false,
    showChildPreview: Boolean,
    voicePreviewPlayer: VoiceCommentPlayer,
    submittedVoices: Map<String, RecordedVoiceComment>,
    sentenceQuotes: Map<String, String>,
    viewModel: BaseCommentViewModel,
    paginationEnvironment: PaginationEnvironment,
    onDeleteComment: (CommentItem) -> Unit,
    onQuickReply: ((parent: CommentItem, row: CommentItem) -> Unit)?,
    onChildCommentClick: ((parent: CommentItem, row: CommentItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val userMessages = rememberUserMessageSink()

    @Composable
    fun SwipeableComment(row: CommentItem, isPreview: Boolean = false) {
        val data = row.item
        // 刷新会换成同 ID 的新数据，本地状态随数据对象重建，不沿用旧的点赞结果。
        var liked by remember(data) { mutableStateOf(data.liked) }
        var likeCount by remember(data) { mutableIntStateOf(data.likeCount) }
        SwipeToReplyContainer(
            modifier = if (isThreadHeader) Modifier else Modifier.testTag("comment_row_${data.id}"),
            onReply = onQuickReply?.takeUnless { readOnly }?.let { reply -> { reply(commentItem, row) } },
        ) {
            CommentItem(
                comment = row,
                isPreview = isPreview,
                readOnly = readOnly,
                voicePlayer = voicePreviewPlayer,
                localVoice = data.voiceInfo?.voiceId?.let(submittedVoices::get),
                quotedSentence = (row.clickTarget?.article as? SegmentCommentHolder)?.segmentContent
                    ?: data.resourceId
                        ?.takeIf {
                            data.resourceType == "segment" && (viewModel !is RootCommentViewModel || !viewModel.isUsingSegmentFallback)
                        }?.let(sentenceQuotes::get),
                isLiked = liked,
                likeCount = likeCount,
                isLikeLoading = viewModel.isLikePending(data.id),
                toggleLike = {
                    viewModel.toggleLikeComment(data, paginationEnvironment, userMessages::showShortMessage) { selected ->
                        liked = selected
                        likeCount = (likeCount + if (selected) 1 else -1).coerceAtLeast(0)
                        data.liked = liked
                        data.likeCount = likeCount
                    }
                },
                onChildCommentClick = onChildCommentClick?.takeIf { !readOnly || showChildPreview }?.let { openReplies ->
                    { child -> openReplies(commentItem, child) }
                },
                onDelete = if (!isThreadHeader && data.canDelete) ({ onDeleteComment(row) }) else null,
                replyCount = data.childCommentCount.takeUnless { isThreadHeader },
            )
        }
    }

    val skin = LocalAppSkinTokens.current
    FeedItemSurface(
        modifier = modifier,
        containerTint = if (isThreadHeader) skin.primary.copy(alpha = 0.06f) else Color.Transparent,
    ) {
        SwipeableComment(commentItem)

        if (showChildPreview && onChildCommentClick != null && commentItem.item.childCommentCount > 0) {
            val children = commentItem.item.childComments
            if (children.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val inset = (AppDimens.AvatarSizeMedium / 2).toPx()
                            val x = if (layoutDirection == LayoutDirection.Ltr) inset else size.width - inset
                            drawLine(skin.outline.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        }.padding(start = AppDimens.Space28),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space4),
                ) {
                    children.forEach { childComment ->
                        key(childComment.id) {
                            SwipeableComment(
                                row = viewModel.createCommentItem(childComment, commentItem.clickTarget?.article ?: viewModel.article),
                                isPreview = true,
                            )
                        }
                    }
                }
            }
            AppTextButton(
                text = CommentsStrings.viewChildCommentCount(commentItem.item.childCommentCount),
                onClick = { onChildCommentClick(commentItem, commentItem) },
                modifier = Modifier
                    .padding(start = AppDimens.Space28)
                    .heightIn(min = AppDimens.TouchTarget)
                    .testTag("comment_child_button_${commentItem.item.id}"),
                contentColor = skin.primary,
            )
        }
    }
}

@Composable
internal fun CommentScreenDeleteDialog(
    isDeletingComment: Boolean,
    deleteCommentError: String?,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AppAlertDialog(
        modifier = Modifier.testTag(COMMENT_DELETE_DIALOG_TAG),
        onDismissRequest = onDismissRequest,
        title = { Text(CommentsStrings.deleteComment) },
        text = {
            Column {
                Text(CommentsStrings.deleteCommentConfirmation)
                deleteCommentError?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            AppTextButton(
                modifier = Modifier.testTag(COMMENT_DELETE_CONFIRM_TAG),
                enabled = !isDeletingComment,
                onClick = onConfirm,
            ) {
                Text(CommentsStrings.delete, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            AppTextButton(
                modifier = Modifier.testTag(COMMENT_DELETE_CANCEL_TAG),
                enabled = !isDeletingComment,
                onClick = onCancel,
            ) {
                Text(CommentsStrings.cancel)
            }
        },
    )
}

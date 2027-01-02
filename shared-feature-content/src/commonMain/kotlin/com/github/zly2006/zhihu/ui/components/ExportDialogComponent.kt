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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.CommentSortOrder
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.export.rememberArticleExportEnvironment
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.ContentExport
import com.github.zly2006.zhihu.ui.state.AccountLaunchedEffect
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_IMAGE_WIDTH_KEY
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.exportByline
import com.github.zly2006.zhihu.util.formatArticleExportDate
import com.github.zly2006.zhihu.util.prepareArticleExportComment
import com.github.zly2006.zhihu.viewmodel.ArticleExportController
import com.github.zly2006.zhihu.viewmodel.ArticleImageExportResult
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.ChildCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.rootCommentUrl
import io.ktor.client.HttpClient
import kotlinx.coroutines.launch

@Composable
internal fun ExportDialogComponent(
    request: ContentExport,
    target: NavDestination,
    content: DataHolder.Content?,
    client: HttpClient?,
    environment: PageEnvironment,
    onDismiss: () -> Unit,
) = key(client, target, request) {
    val controller = ArticleExportController(content, client, rememberUserMessageSink())
    if (request == ContentExport.Markdown) {
        AccountLaunchedEffect(Unit) {
            controller.exportToClipboard(environment)
            onDismiss()
        }
    }

    var snapshot by remember {
        mutableStateOf<List<DataHolder.Comment>?>(if (request == ContentExport.Image) emptyList() else null)
    }
    if (request is ContentExport.Comments) {
        CommentPicker(target, request.initial, environment, onDismiss) { snapshot = it }
    }
    snapshot?.let { comments ->
        ShareImagePreview(
            controller = controller,
            comments = comments,
            onBack = { if (request is ContentExport.Comments) snapshot = null else onDismiss() },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ShareImagePreview(
    controller: ArticleExportController,
    comments: List<DataHolder.Comment>,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val settings = rememberSettingsStore()
    var width by remember {
        mutableStateOf(ArticleExportImageWidth.fromSetting(settings.getStringOrNull(ARTICLE_EXPORT_IMAGE_WIDTH_KEY)))
    }

    val images = rememberArticleExportEnvironment {
        AppAlertDialog(
            onDismissRequest = onBack,
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppSpinner(size = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(ContentStrings.creatingImage)
                }
            },
            confirmButton = { AppTextButton(ContentStrings.cancel, onBack) },
        )
    }
    AccountLaunchedEffect(width) {
        when (val result = controller.exportToImage(images, comments, width)) {
            ArticleImageExportResult.Close -> {
                onDismiss()
            }

            ArticleImageExportResult.Edit -> {
                onBack()
            }

            is ArticleImageExportResult.Resize -> {
                settings.putString(ARTICLE_EXPORT_IMAGE_WIDTH_KEY, result.width.name)
                width = result.width
            }
        }
    }
}

@Composable
private fun CommentPicker(
    target: NavDestination,
    initial: DataHolder.Comment?,
    environment: PageEnvironment,
    onDismiss: () -> Unit,
    onPreview: (List<DataHolder.Comment>) -> Unit,
) {
    val skin = LocalAppSkinTokens.current
    val selected = remember { mutableStateListOf<DataHolder.Comment>().apply { if (initial != null) add(initial) } }
    var thread by remember { mutableStateOf<DataHolder.Comment?>(null) }
    var arranging by remember { mutableStateOf(initial != null) }
    val parent = thread
    val roots = rememberLazyListState()
    val replies = key(parent?.id) { rememberLazyListState() }
    val list = if (parent == null) roots else replies
    val selectionList = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun back() {
        when {
            arranging -> arranging = false
            parent != null -> thread = null
            else -> onDismiss()
        }
    }

    val model = when {
        arranging -> {
            null
        }

        parent == null -> {
            viewModel(key = "export:${target.rootCommentUrl}") { RootCommentViewModel(target) }
        }

        else -> {
            viewModel(key = "export:${target.rootCommentUrl}:${parent.id}") {
                ChildCommentViewModel(CommentHolder(parent.id, target))
            }
        }
    }
    LaunchedEffect(model) {
        if (model != null && !model.hasLoaded && !model.isLoading) model.loadMore(environment)
    }
    if (!LocalAppOverlayVisibility.current()) return
    AppWindowDialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(skin.surface)
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (arranging || parent != null) AppTextButton(WidgetsStrings.goBack, ::back)
                Text(
                    when {
                        arranging -> ContentStrings.exportCommentCount(selected.size)
                        parent != null -> CommentsStrings.replies
                        else -> ContentStrings.selectExportComments
                    },
                    Modifier.weight(1f),
                    style = skin.title3,
                    color = skin.onSurface,
                )
                AppTextButton(ContentStrings.close, onDismiss)
            }
            if (model != null && model.supportsSorting) {
                AppSegmentedControl(
                    options = listOf(CommentsStrings.sortTop, CommentsStrings.sortNewest),
                    selectedIndex = if (model.sortOrder == CommentSortOrder.SCORE) 0 else 1,
                    onSelect = { index ->
                        val order = if (index == 0) CommentSortOrder.SCORE else CommentSortOrder.TIME
                        if (order != model.sortOrder) {
                            model.changeSortOrder(order, environment)
                            scope.launch { list.scrollToItem(0) }
                        }
                    },
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("export_comments"),
                state = if (arranging) selectionList else list,
            ) {
                if (model == null) {
                    itemsIndexed(selected, key = { _, comment -> comment.id }) { index, comment ->
                        ExportCommentRow(comment, index, onToggle = null)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            AppIconButton(
                                onClick = { selected.add(index - 1, selected.removeAt(index)) },
                                enabled = index > 0,
                            ) { AppIcon(Icons.Default.ArrowUpward, ContentStrings.moveUp) }
                            AppIconButton(
                                onClick = { selected.add(index + 1, selected.removeAt(index)) },
                                enabled = index < selected.lastIndex,
                            ) { AppIcon(Icons.Default.ArrowDownward, ContentStrings.moveDown) }
                            AppTextButton(ContentStrings.removeComment, {
                                selected.removeAt(index)
                                if (selected.isEmpty()) arranging = false
                            })
                        }
                    }
                } else {
                    val rows = model.allData.filterNot { it.isDelete || it.id == parent?.id }
                    items(listOfNotNull(parent) + rows, key = { it.id }) { comment ->
                        val index = selected.indexOfFirst { it.id == comment.id }
                        ExportCommentRow(comment, index) {
                            if (!selected.removeAll { it.id == comment.id }) selected.add(comment)
                        }
                        if (parent == null && (comment.childCommentCount > 0 || comment.childComments.isNotEmpty())) {
                            AppTextButton(
                                ContentStrings.exportReplies(maxOf(comment.childCommentCount, comment.childComments.size)),
                                { thread = comment },
                                Modifier.padding(start = 40.dp),
                            )
                        }
                    }
                    item {
                        val error = model.errorMessage
                        when {
                            model.isLoading -> {
                                AppSpinner(size = 24.dp)
                            }

                            error != null -> {
                                Text(error, color = skin.error)
                                AppTextButton(ContentStrings.retry, { model.retry(environment) })
                            }

                            !model.isEnd && model.hasNextPage -> {
                                AppTextButton(ContentStrings.loadMore, { model.loadMore(environment) })
                            }

                            rows.isEmpty() && model.hasLoaded -> {
                                Text(model.commentClosedMessage ?: if (parent == null) CommentsStrings.noComments else CommentsStrings.noReplies)
                            }
                        }
                    }
                }
            }
            if (!arranging && selected.isNotEmpty()) {
                Text(ContentStrings.exportOrder, style = skin.footnote2, color = skin.onSurfaceVariantSummary)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppTextButton(
                    if (arranging) ContentStrings.addMoreComments else ContentStrings.exportCommentCount(selected.size),
                    { arranging = !arranging },
                    Modifier.weight(1f),
                    enabled = selected.isNotEmpty(),
                )
                AppButton(ContentStrings.previewExport, { onPreview(selected.toList()) }, Modifier.weight(1f), enabled = selected.isNotEmpty())
            }
        }
    }
}

@Composable
private fun ExportCommentRow(comment: DataHolder.Comment, index: Int, onToggle: (() -> Unit)?) {
    val skin = LocalAppSkinTokens.current
    val (text, attachments) = remember(comment.content) {
        val prepared = prepareArticleExportComment(comment.author.name, comment.content)
        val body = Ksoup.parseBodyFragment(prepared.contentHtml)
        body.text() to (prepared.imageSources + body.select("img").map { it.attr("src") }).distinct()
    }
    val selectable = text.isNotBlank() || attachments.isNotEmpty()
    val toggle = if (onToggle != null) {
        Modifier.toggleable(index >= 0, enabled = selectable, role = Role.Checkbox) { onToggle() }
    } else {
        Modifier
    }
    Row(
        Modifier.fillMaxWidth().then(toggle).padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(comment.author.avatarUrl, null, Modifier.size(36.dp).clip(CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(comment.exportByline, style = skin.title4, color = skin.onSurface)
            if (text.isNotBlank()) Text(text, style = skin.main, color = skin.onSurface)
            if (attachments.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    attachments.forEach { url ->
                        AsyncImage(model = url, contentDescription = CommentsStrings.image, modifier = Modifier.size(72.dp))
                    }
                }
            }
            if (comment.voiceInfo != null) Text(ContentStrings.voiceExportHint, style = skin.footnote1, color = skin.onSurfaceVariantSummary)
            if (comment.createdTime > 0) {
                Text(formatArticleExportDate(comment.createdTime * 1000L), style = skin.footnote2, color = skin.onSurfaceVariantSummary)
            }
        }
        Box(
            Modifier.size(28.dp).then(
                if (index >= 0) {
                    Modifier.background(skin.primary, CircleShape)
                } else {
                    Modifier.border(1.dp, if (selectable) skin.outline else skin.disabledOnSurface, CircleShape)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (index >= 0) Text((index + 1).toString(), color = skin.onPrimary, style = skin.footnote1)
        }
    }
}

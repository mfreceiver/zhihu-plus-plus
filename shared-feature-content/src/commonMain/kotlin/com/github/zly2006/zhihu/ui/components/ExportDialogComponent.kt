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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.export.rememberArticleExportEnvironment
import com.github.zly2006.zhihu.i18n.CommentsStrings
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.runtime.platform.rememberUserMessageSink
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_IMAGE_WIDTH_KEY
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.exportByline
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.util.prepareArticleExportComment
import com.github.zly2006.zhihu.viewmodel.ArticleExportController
import com.github.zly2006.zhihu.viewmodel.PageEnvironment
import com.github.zly2006.zhihu.viewmodel.comment.ChildCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.RootCommentViewModel
import com.github.zly2006.zhihu.viewmodel.comment.rootCommentUrl
import io.ktor.client.HttpClient
import kotlinx.coroutines.launch

@Composable
internal fun ExportDialogComponent(
    target: NavDestination,
    content: DataHolder.Content?,
    client: HttpClient?,
    environment: PageEnvironment,
    onDismiss: () -> Unit,
) = key(client, target) {
    val scope = rememberAccountCoroutineScope()
    val settings = rememberSettingsStore()
    val images = rememberArticleExportEnvironment()
    val controller = ArticleExportController(content, client, rememberUserMessageSink())
    var imageWidth by remember(settings) {
        mutableStateOf(ArticleExportImageWidth.fromSetting(settings.getStringOrNull(ARTICLE_EXPORT_IMAGE_WIDTH_KEY)))
    }
    var busy by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var thread by remember { mutableStateOf<DataHolder.Comment?>(null) }
    val selected = remember { mutableStateListOf<DataHolder.Comment>() }
    val roots = rememberLazyListState()

    fun back() {
        if (busy) return
        when {
            thread != null -> thread = null
            picking -> picking = false
            else -> onDismiss()
        }
    }

    fun export(action: suspend () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (action()) onDismiss()
            } finally {
                busy = false
            }
        }
    }

    val parent = thread
    val model = if (!picking) {
        null
    } else if (parent == null) {
        viewModel(key = "export:${target.rootCommentUrl}") { RootCommentViewModel(target) }
    } else {
        viewModel(key = "export:${target.rootCommentUrl}:${parent.id}") {
            ChildCommentViewModel(CommentHolder(parent.id, target))
        }
    }
    LaunchedEffect(model) {
        if (model != null && !model.hasLoaded && !model.isLoading) model.loadMore(environment)
    }

    AppAlertDialog(
        onDismissRequest = ::back,
        title = {
            Text(
                when {
                    !picking -> ContentStrings.exportContent
                    thread != null -> CommentsStrings.replies
                    else -> ContentStrings.selectExportComments
                },
            )
        },
        confirmButton = {
            if (picking) {
                AppTextButton(ContentStrings.previewExport, {
                    val snapshot = selected.toList()
                    export { controller.exportToImage(images, snapshot, imageWidth) }
                }, enabled = selected.isNotEmpty() && !busy)
            } else {
                AppTextButton(ContentStrings.cancel, ::back, enabled = !busy)
            }
        },
        dismissButton = if (picking) {
            { AppTextButton(WidgetsStrings.goBack, ::back, enabled = !busy) }
        } else {
            null
        },
        text = {
            if (model != null) {
                Text(ContentStrings.exportCommentCount(selected.size), color = MaterialTheme.colorScheme.primary)
                Text(ContentStrings.exportOrder, style = MaterialTheme.typography.bodySmall)
                val rows = model.allData.filterNot { it.isDelete || it.id == parent?.id }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp).testTag("export_comments"),
                    state = if (parent == null) roots else rememberLazyListState(),
                ) {
                    if (parent != null) item { Text(parent.author.name, style = MaterialTheme.typography.titleMedium) }
                    items(rows, key = { it.id }) { comment ->
                        val index = selected.indexOfFirst { it.id == comment.id }
                        ExportCommentRow(comment, index, !busy) {
                            if (!selected.removeAll { it.id == comment.id }) selected.add(comment)
                        }
                        if (parent == null && (comment.childCommentCount > 0 || comment.childComments.isNotEmpty())) {
                            AppTextButton(ContentStrings.exportReplies(maxOf(comment.childCommentCount, comment.childComments.size)), { thread = comment }, enabled = !busy)
                        }
                    }
                    item {
                        val error = model.errorMessage
                        when {
                            model.isLoading -> {
                                AppSpinner(size = 24.dp)
                            }

                            error != null -> {
                                Text(error)
                                AppTextButton(ContentStrings.retry, { model.retry(environment) }, enabled = !busy)
                            }

                            !model.isEnd && model.hasNextPage -> {
                                AppTextButton(ContentStrings.loadMore, { model.loadMore(environment) }, enabled = !busy)
                            }

                            rows.isEmpty() && model.hasLoaded -> {
                                Text(model.commentClosedMessage ?: if (parent == null) CommentsStrings.noComments else CommentsStrings.noReplies)
                            }
                        }
                    }
                }
            } else {
                ExportOption(ContentStrings.exportImage, Icons.Filled.Image, !busy) {
                    export { controller.exportToImage(images, emptyList(), imageWidth) }
                }
                ExportOption(ContentStrings.exportImageWithComments, Icons.Filled.Forum, !busy) { picking = true }
                ExportOption(ContentStrings.copyMarkdown, Icons.Filled.ContentCopy, !busy) {
                    export { controller.exportToClipboard(environment) }
                }
                Text(
                    ContentStrings.exportImageWidth,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
                )
                AppSegmentedControl(
                    options = listOf(ContentStrings.exportImageWidthNarrow, ContentStrings.exportImageWidthStandard, ContentStrings.exportImageWidthWide),
                    selectedIndex = imageWidth.ordinal,
                    onSelect = { index ->
                        imageWidth = ArticleExportImageWidth.entries[index]
                        settings.putString(ARTICLE_EXPORT_IMAGE_WIDTH_KEY, imageWidth.name)
                    },
                    enabled = !busy,
                )
            }
            if (busy) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppSpinner(size = 16.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(ContentStrings.exporting)
                }
            }
        },
    )
}

@Composable
private fun ExportOption(title: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    AppTextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = enabled) {
        AppIcon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Text(title, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ExportCommentRow(comment: DataHolder.Comment, index: Int, enabled: Boolean, onToggle: () -> Unit) {
    val prepared = remember(comment.content) { prepareArticleExportComment(comment.author.name, comment.content, "") }
    val body = remember(prepared) { Ksoup.parseBodyFragment(prepared.contentHtml) }
    val text = remember(body) { body.text() }
    val attachments = remember(body, prepared) {
        (prepared.imageSources + body.select("img").map { it.attr("src") }).distinct()
    }
    val selectable = enabled && (text.isNotBlank() || attachments.isNotEmpty())
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(index >= 0, enabled = selectable, role = Role.Checkbox) { onToggle() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(comment.exportByline, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium)
            attachments.forEach { url ->
                AsyncImage(model = url, contentDescription = CommentsStrings.image, modifier = Modifier.size(80.dp))
            }
            if (comment.voiceInfo != null) {
                Text(CommentsStrings.voice)
            }
            Text(formatFullDateTime(comment.createdTime).dropLast(3), style = MaterialTheme.typography.bodySmall)
        }
        if (index >= 0) Text((index + 1).toString(), color = MaterialTheme.colorScheme.primary)
        AppCheckbox(index >= 0, null, Modifier.clearAndSetSemantics {}, enabled = selectable)
    }
}

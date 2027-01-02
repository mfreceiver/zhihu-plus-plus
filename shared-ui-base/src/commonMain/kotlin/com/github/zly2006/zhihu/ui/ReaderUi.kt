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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.export.ExcerptImagePreview
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.markdown.MarkdownSearchState
import com.github.zly2006.zhihu.markdown.RenderMarkdown
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.util.ArticleExportSource

/** 与文章、问题共用渲染设置，避免用户的 WebView/Markdown 选择仅对部分正文生效。 */
@Composable
fun PinHtmlContent(html: String, scrollState: ScrollState, searchState: MarkdownSearchState?, excerptSource: ArticleExportSource) {
    val settings = rememberSettingsStore()
    if (settings.getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false) &&
        isLegacyWebViewSupported
    ) {
        WebViewExcerptExport(excerptSource) { ZhihuHtmlWebViewContent(html) }
    } else {
        Spacer(Modifier.height(10.dp))
        RenderMarkdown(
            html = html,
            excerptSource = excerptSource,
            modifier = Modifier.questionSelectionWorkaround(),
            scrollState = scrollState,
            selectable = true,
            enableScroll = false,
            searchState = searchState,
        )
    }
}

internal val LocalExportWebSelection = compositionLocalOf<((String) -> Unit)?> { null }

/** 仅正文阅读器提供选区导出；网页浏览和编辑预览不接入。 */
@Composable
fun WebViewExcerptExport(source: ArticleExportSource, content: @Composable () -> Unit) {
    val owner = rememberZhihuAccountStore().client
    var excerpt by remember(owner, source.url) { mutableStateOf<String?>(null) }
    val select = remember(owner, source.url) { { text: String -> excerpt = text } }
    CompositionLocalProvider(LocalExportWebSelection provides select, content = content)
    excerpt?.let { ExcerptImagePreview(it, source) { excerpt = null } }
}

expect val isLegacyWebViewSupported: Boolean

@Composable
expect fun ZhihuHtmlWebViewContent(html: String)

@Composable
expect fun ArticleWebViewContent(
    article: Article,
    html: String,
    title: String,
    scrollState: ScrollState,
    rememberedScrollY: Int,
    rememberedScrollYSync: Boolean,
    onRememberedScrollYSyncChange: (Boolean) -> Unit,
    onImageLoadFailed: () -> Unit,
    onDoubleTap: () -> Unit,
)

/** 过滤部分设备文本选择菜单中的非预期系统项。 */
expect fun Modifier.articleMarkdownSelectionWorkaround(): Modifier

/** 平台不支持 WebView 时仍需保留正文渲染，使用 Compose Markdown。 */
@Composable
fun QuestionDetailContent(
    questionId: Long,
    html: String,
) {
    val settings = rememberSettingsStore()
    if (settings.getBoolean(ARTICLE_USE_WEBVIEW_PREFERENCE_KEY, false) &&
        isLegacyWebViewSupported
    ) {
        QuestionDetailWebViewContent(
            questionId = questionId,
            html = html,
        )
    } else {
        RenderMarkdown(
            html = html,
            modifier = Modifier.questionSelectionWorkaround(),
            selectable = true,
            enableScroll = false,
        )
    }
}

@Composable
expect fun QuestionDetailWebViewContent(
    questionId: Long,
    html: String,
)

fun articleActionText(
    article: Article,
    questionId: Long,
    title: String,
    authorName: String,
): String =
    articleWebUrl(article, questionId) + "\n" + when (article.type) {
        ArticleType.Answer -> ReaderStrings.answerAttribution(title, authorName)
        ArticleType.Article -> ReaderStrings.articleAttribution(title, authorName)
    }

fun articleWebUrl(article: Article, questionId: Long): String =
    when (article.type) {
        ArticleType.Answer -> {
            val parentId = questionId.takeIf { it > 0 } ?: article.questionId
            if (parentId > 0) "https://www.zhihu.com/question/$parentId/answer/${article.id}" else "https://www.zhihu.com/answer/${article.id}"
        }

        ArticleType.Article -> {
            "https://zhuanlan.zhihu.com/p/${article.id}"
        }
    }

/** 仅 Android 支持状态栏沉浸控制；Desktop/iOS 不执行此效果。 */
@Composable
expect fun ArticleImmersiveModeEffect(immersive: Boolean)

/** 离开文章后恢复 Android 状态栏，避免沉浸状态留在其他页面。 */
@Composable
expect fun LeaveImmersiveModeCleanup()

expect fun Modifier.questionSelectionWorkaround(): Modifier

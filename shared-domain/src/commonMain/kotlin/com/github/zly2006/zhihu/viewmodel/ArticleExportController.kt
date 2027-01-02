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

package com.github.zly2006.zhihu.viewmodel

import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.markdown.htmlToMdAst
import com.github.zly2006.zhihu.markdown.toMarkdown
import com.github.zly2006.zhihu.platform.UserMessageSink
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.buildArticleExportCommentsHtml
import com.github.zly2006.zhihu.util.buildArticleExportData
import com.github.zly2006.zhihu.util.exportByline
import com.github.zly2006.zhihu.util.formatFullDateTime
import com.github.zly2006.zhihu.util.prepareArticleExportComment
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class ArticleExportController(
    private val source: DataHolder.Content?,
    private val httpClient: HttpClient?,
    private val userMessages: UserMessageSink,
) {
    suspend fun exportToImage(
        environment: ArticleExportContentEnvironment,
        comments: List<DataHolder.Comment>,
        width: ArticleExportImageWidth,
    ): Boolean {
        val includeComments = comments.isNotEmpty()
        return try {
            withExportAccount(environment, httpClient) {
                val content = checkNotNull(source) { DomainStrings.contentNotReady }
                val commentsHtml = withContext(Dispatchers.Default) {
                    buildArticleExportCommentsHtml(
                        comments.map { comment ->
                            prepareArticleExportComment(
                                authorName = comment.exportByline,
                                content = comment.content,
                                createdTimeText = formatFullDateTime(comment.createdTime).dropLast(3),
                            )
                        },
                    )
                }
                ensureExportAccountActive()
                environment.exportImage(
                    content = content,
                    includeAppAttribution = false,
                    extraSectionsHtml = commentsHtml,
                    includeComments = includeComments,
                    width = width,
                ) == ArticleImageExportResult.Delivered
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.e("ArticleExport", "Image export failed", e)
            userMessages.showShortMessage(
                if (includeComments) DomainStrings.imageCommentsExportFailed(e.message.orEmpty()) else DomainStrings.imageExportFailed(e.message.orEmpty()),
            )
            false
        }
    }

    private fun convertToMarkdown(content: DataHolder.Content): String {
        val data = buildArticleExportData(content, includeAppAttribution = false)
        return buildString {
            append("# ${data.title}\n\n")

            append(DomainStrings.markdownAuthor(data.authorName)).append("\n\n")
            if (data.authorBio.isNotEmpty()) {
                append(DomainStrings.markdownBio(data.authorBio)).append("\n\n")
            }

            append("---\n\n")
            append(htmlToMdAst(data.content, noNativeBlock = true).toMarkdown())
        }
    }

    suspend fun exportToClipboard(environment: ClipboardEnvironment): Boolean {
        currentCoroutineContext().ensureActive()
        if (source == null) {
            userMessages.showShortMessage(DomainStrings.contentNotReady)
            return false
        }
        val markdown = try {
            withContext(Dispatchers.Default) { convertToMarkdown(source) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            AppLog.e("ArticleExport", "Markdown conversion failed", error)
            userMessages.showShortMessage(DomainStrings.exportFailed)
            return false
        }
        return try {
            environment.setPlainTextClipboard(DomainStrings.articleClipboard, markdown)
            withContext(Dispatchers.Main) {
                userMessages.showShortMessage(DomainStrings.articleCopied)
                true
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            withContext(Dispatchers.Main) {
                userMessages.showLongMessage(DomainStrings.clipboardDenied)
                false
            }
        }
    }
}

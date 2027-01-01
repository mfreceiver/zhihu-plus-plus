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

package com.github.zly2006.zhihu.export

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_IMAGE_WIDTH_KEY
import com.github.zly2006.zhihu.util.ARTICLE_EXPORT_TEMPLATE_ASSET
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportImageWidth
import com.github.zly2006.zhihu.util.ArticleExportSource
import com.github.zly2006.zhihu.util.buildExcerptExportFileName
import com.github.zly2006.zhihu.util.escapeArticleExportHtml
import com.github.zly2006.zhihu.util.renderExcerptExportHtml
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** 使用文章导出模板生成摘录图片并提供预览交付。 */
@Composable
actual fun ExcerptImagePreview(text: String, source: ArticleExportSource?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    val settings = rememberSettingsStore()
    val width = ArticleExportImageWidth.fromSetting(settings.getStringOrNull(ARTICLE_EXPORT_IMAGE_WIDTH_KEY))
    val session = remember(text, source, owner, width) { ImageExportSession() }
    DisposableEffect(session) { onDispose { session.dispose() } }
    LaunchedEffect(text, source, owner, width) {
        val renderer = AndroidArticleExportRenderer(context, owner)
        var prepared: AndroidPreparedExportWebView? = null
        var captured: Bitmap? = null
        val deadline = TimeSource.Monotonic.markNow() + 15.seconds
        try {
            withTimeout(15_000L) {
                owner.withCurrentOwnerOperation {
                    val avatar = source?.avatarUrl?.takeIf { it.isNotBlank() }?.let { downloadExcerptAvatarDataUri(owner, it) }
                    val html = withContext(Dispatchers.Default) {
                        val name = source?.authorName?.ifBlank { WidgetsStrings.anonymousAuthor }.orEmpty()
                        val initial = if (name.isEmpty()) "" else name.substring(0, Character.charCount(name.codePointAt(0)))
                        val avatarHtml = if (avatar != null) "<img class=\"author-avatar\" src=\"$avatar\">" else "<div class=\"author-avatar author-avatar-placeholder\" style=\"display:flex;align-items:center;justify-content:center\">${escapeArticleExportHtml(initial)}</div>"
                        val qr = source
                            ?.url
                            ?.takeIf { it.isNotBlank() }
                            ?.let(::buildSourceQrSvg)
                            .orEmpty()
                        renderExcerptExportHtml(context.readAndroidExportAsset(ARTICLE_EXPORT_TEMPLATE_ASSET), text, source, avatarHtml, qr, width)
                    }
                    prepared = renderer.prepareExportWebView(html, width.viewportWidthCss, 10_000L, skipFootnotes = true, initialCheckDelayMs = 120L, pollDelayMs = 80L, inlineImages = false)
                    captured = renderer.captureExportBitmap(requireNotNull(prepared), maxHeightPx = 12_000)
                    val webView = requireNotNull(prepared).webView
                    prepared = null
                    withContext(NonCancellable) { renderer.destroyExportWebView(webView) }
                    withContext(Dispatchers.Main) {
                        if (deadline.hasPassedNow()) throw IllegalStateException(DomainStrings.renderTimedOut)
                        val image = requireNotNull(captured)
                        captured = null
                        session.attachBitmap(image)
                    }
                }
            }
        } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
            androidUserMessageSink(context).showShortMessage(DomainStrings.renderTimedOut)
            onDismiss()
        } catch (error: CancellationException) {
            throw error
        } catch (error: ExcerptTooLongException) {
            androidUserMessageSink(context).showShortMessage(WidgetsStrings.excerptTooLong)
            onDismiss()
        } catch (error: Exception) {
            androidUserMessageSink(context).showShortMessage(DomainStrings.imageExportFailed(error.message.orEmpty()))
            onDismiss()
        } finally {
            withContext(NonCancellable + Dispatchers.Main) {
                captured?.recycle()
                prepared?.let { pending ->
                    runCatching { renderer.destroyExportWebView(pending.webView) }.onFailure { error ->
                        AppLog.e("ExcerptExport", "Export renderer cleanup failed", error)
                    }
                }
            }
        }
    }
    ImageExportPreview(session, owner, buildExcerptExportFileName(source, "jpg"), DomainStrings.imageSaved, source != null && source.url.isNotBlank()) { session.requestClose(onDismiss) }
}

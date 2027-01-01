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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.Xml
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.ArticleExportBudgetExceeded
import com.github.zly2006.zhihu.util.downloadArticleExportImage
import com.github.zly2006.zhihu.util.inlineArticleExportImagesForOfflineHtml
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt

internal data class AndroidPreparedExportWebView(
    val webView: WebView,
    val viewportWidthPx: Int,
    val contentHeightPx: Int,
)

private const val ARTICLE_EXPORT_DPI = 200f

internal class ExcerptTooLongException : IllegalStateException()

/** 使用不携带账号凭据的临时客户端下载摘录头像，失败时交由调用方使用占位图。 */
internal suspend fun downloadExcerptAvatarDataUri(accountClient: ZhihuAccountClient, avatarUrl: String): String? = withContext(Dispatchers.Default) {
    if (avatarUrl.isBlank()) return@withContext null
    try {
        HttpClient(accountClient.httpClient().engine) {
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = 3_000L }
        }.use { client ->
            val image = downloadArticleExportImage(client, avatarUrl, maxBytes = 2 * 1024 * 1024, imageTimeoutMs = 3_000L)
            require(image.mimeType != "image/svg+xml")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size, bounds)
            require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 192) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(image.bytes, 0, image.bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: error("Invalid avatar image")
            try {
                "data:${image.mimeType};base64,${Base64.Default.encode(image.bytes)}"
            } finally {
                decoded.recycle()
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}

private fun validateImageBounds(bytes: ByteArray, maxDimension: Int, maxPixels: Long): Long {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    val pixels = options.outWidth.toLong() * options.outHeight
    require(options.outWidth in 1..maxDimension && options.outHeight in 1..maxDimension && pixels <= maxPixels)
    return pixels
}

private fun validateSvgBounds(bytes: ByteArray): Long {
    require(bytes.size <= 256 * 1024) { "Unsupported SVG" }
    try {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(ByteArrayInputStream(bytes), null)
        val forbidden = setOf(
            "script",
            "style",
            "foreignobject",
            "image",
            "use",
            "filter",
            "pattern",
            "mask",
            "marker",
            "animate",
            "animatetransform",
            "animatemotion",
            "set",
        )
        val forbiddenAttrs = setOf("style", "font-size", "marker-start", "marker-mid", "marker-end", "filter", "mask")
        val lengthPattern = Regex("^(?:\\d+(?:\\.\\d+)?|\\.\\d+)(px|pt)?$")
        var elements = 0
        var pixels = 0L
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            require(event != XmlPullParser.DOCDECL) { "Unsupported SVG" }
            if (event == XmlPullParser.START_TAG) {
                val name = parser.name.lowercase()
                require(name !in forbidden && !name.startsWith("fe") && ++elements <= 500) { "Unsupported SVG" }
                for (i in 0 until parser.attributeCount) {
                    require(parser.getAttributeName(i).lowercase() !in forbiddenAttrs) { "Unsupported SVG" }
                }
                if (elements == 1) {
                    require(name == "svg") { "Unsupported SVG" }

                    // 按 XML 规范精确匹配无命名空间且大小写一致的属性，拒绝重复声明。
                    fun exactAttr(attrName: String): String? {
                        var found: String? = null
                        for (i in 0 until parser.attributeCount) {
                            if (parser.getAttributeNamespace(i).isEmpty() && parser.getAttributeName(i) == attrName) {
                                require(found == null) { "Unsupported SVG" }
                                found = parser.getAttributeValue(i)
                            }
                        }
                        return found
                    }

                    val viewBoxRaw = exactAttr("viewBox")
                    if (viewBoxRaw != null) {
                        val ws = "[ \\t\\n\\r\\u000C]"
                        val num = "[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)(?:[eE][+-]?\\d+)?"
                        val sep = "(?:$ws*,$ws*|$ws+)"
                        val match = Regex("^$ws*($num)$sep($num)$sep($num)$sep($num)$ws*$").matchEntire(viewBoxRaw)
                        val nums = match?.groupValues?.drop(1)?.map { it.toDoubleOrNull() }
                        require(nums != null && nums.all { it != null && it.isFinite() }) { "Unsupported SVG" }
                        val vbWidth = requireNotNull(nums[2])
                        val vbHeight = requireNotNull(nums[3])
                        require(vbWidth > 0.0 && vbWidth <= 4096.0 && vbHeight > 0.0 && vbHeight <= 4096.0) { "Unsupported SVG" }
                    }

                    // 仅接受绝对像素/磅值且不做 Unicode trim，避免与 Chromium 空白解析分叉。
                    fun parseLengthPx(raw: String): Double? {
                        val match = lengthPattern.matchEntire(raw) ?: return null
                        val unit = match.groupValues[1]
                        val number = raw.removeSuffix(unit).toDoubleOrNull() ?: return null
                        val px = if (unit == "pt") number * (4.0 / 3.0) else number
                        return px.takeIf { it.isFinite() && it > 0.0 }
                    }

                    val width = exactAttr("width")?.let(::parseLengthPx)
                    val height = exactAttr("height")?.let(::parseLengthPx)
                    require(width != null && height != null && width <= 4096.0 && height <= 4096.0) { "Unsupported SVG" }
                    pixels = kotlin.math.ceil(width).toLong() * kotlin.math.ceil(height).toLong()
                    require(pixels in 1L..16_000_000L) { "Unsupported SVG" }
                }
            }
            event = parser.nextToken()
        }
        require(elements > 0 && pixels > 0L) { "Unsupported SVG" }
        return pixels
    } catch (error: Exception) {
        throw IllegalArgumentException("Unsupported SVG", error)
    }
}

internal class AndroidArticleExportRenderer(
    private val context: Context,
    private val accountClient: ZhihuAccountClient,
) {
    /** [viewportWidthCss] 为排版视口的 CSS 宽度，与屏幕宽度无关，各设备导出的每行字数一致。 */
    suspend fun prepareExportWebView(
        htmlContent: String,
        viewportWidthCss: Int,
        timeoutMs: Long,
        skipFootnotes: Boolean = false,
        initialCheckDelayMs: Long = 450L,
        pollDelayMs: Long = 180L,
        inlineImages: Boolean = true,
    ): AndroidPreparedExportWebView {
        val mainHandler = Handler(Looper.getMainLooper())
        var pendingWebView: WebView? = null
        var isFinished = false
        try {
            val offlineHtml = if (!inlineImages) {
                htmlContent
            } else {
                withContext(Dispatchers.Default) {
                    withTimeoutOrNull(timeoutMs) {
                        val decodedPixels = AtomicLong()
                        inlineArticleExportImagesForOfflineHtml(
                            html = htmlContent,
                            httpClient = accountClient.httpClient(),
                            replaceFailedImagesWithPlaceholder = true,
                            maxTotalImageBytes = 128L * 1024 * 1024,
                            validateImage = { bytes, mime ->
                                val pixels = if (mime == "image/svg+xml") {
                                    validateSvgBounds(bytes)
                                } else {
                                    validateImageBounds(bytes, 16384, 64_000_000L)
                                }
                                if (decodedPixels.addAndGet(pixels) > 128_000_000L) throw ArticleExportBudgetExceeded()
                            },
                        )
                    } ?: throw IllegalStateException(DomainStrings.renderTimedOut)
                }
            }
            return withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { continuation ->
                    val webView = createExportWebView()
                    pendingWebView = webView
                    val viewportWidthPx = (viewportWidthCss * context.resources.displayMetrics.density)
                        .roundToInt()
                        .coerceAtLeast(1)
                    var timeoutRunnable = Runnable {}

                    fun fail(error: Throwable) {
                        if (isFinished) return
                        isFinished = true
                        mainHandler.removeCallbacks(timeoutRunnable)
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }

                    fun finish(contentHeightPx: Int) {
                        if (isFinished) return
                        measureAndLayoutExportWebView(
                            webView = webView,
                            widthPx = viewportWidthPx,
                            heightPx = contentHeightPx.coerceAtLeast(1),
                        )
                        isFinished = true
                        mainHandler.removeCallbacks(timeoutRunnable)
                        if (continuation.isActive) {
                            continuation.resume(
                                AndroidPreparedExportWebView(
                                    webView = webView,
                                    viewportWidthPx = viewportWidthPx,
                                    contentHeightPx = contentHeightPx,
                                ),
                            )
                        }
                    }

                    fun scheduleReadinessCheck(
                        attempt: Int = 0,
                        lastHeightPx: Int = -1,
                        stablePasses: Int = 0,
                    ) {
                        mainHandler.postDelayed({
                            if (isFinished) return@postDelayed

                            val density = webView.resources.displayMetrics.density
                            val contentHeightPx = maxOf(
                                (webView.contentHeight * density).roundToInt(),
                                webView.measuredHeight,
                                webView.height,
                                1,
                            )
                            if (contentHeightPx <= 1 && attempt >= 24) {
                                fail(IllegalStateException(DomainStrings.renderEmpty))
                                return@postDelayed
                            }

                            measureAndLayoutExportWebView(
                                webView = webView,
                                widthPx = viewportWidthPx,
                                heightPx = contentHeightPx.coerceAtLeast(1),
                            )

                            val nextStablePasses = if (contentHeightPx == lastHeightPx) stablePasses + 1 else 0
                            if (contentHeightPx > 1 && (nextStablePasses >= 2 || attempt >= 24)) {
                                finish(contentHeightPx)
                            } else {
                                scheduleReadinessCheck(
                                    attempt = attempt + 1,
                                    lastHeightPx = contentHeightPx,
                                    stablePasses = nextStablePasses,
                                )
                            }
                        }, if (attempt == 0) initialCheckDelayMs else pollDelayMs)
                    }

                    timeoutRunnable = Runnable { fail(IllegalStateException(DomainStrings.renderTimedOut)) }
                    continuation.invokeOnCancellation {
                        mainHandler.post {
                            isFinished = true
                            mainHandler.removeCallbacksAndMessages(null)
                        }
                    }
                    webView.webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            if (!isFinished) {
                                if (skipFootnotes) {
                                    scheduleReadinessCheck()
                                } else {
                                    injectExportFootnoteScript(webView) {
                                        if (!isFinished) scheduleReadinessCheck()
                                    }
                                }
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: android.webkit.WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame != false) fail(IllegalStateException(DomainStrings.renderLoadError))
                        }
                    }
                    measureAndLayoutExportWebView(webView, viewportWidthPx, 1)
                    mainHandler.postDelayed(timeoutRunnable, timeoutMs)
                    // 正文资源已绝对化并内联；导出页不得取得真实知乎 origin 的权限。
                    webView.loadDataWithBaseURL("about:blank", offlineHtml, "text/html", "UTF-8", null)
                }
            }
        } catch (error: Throwable) {
            // resume 和 withContext 返回可取消；未移交的 WebView 仍须回收。
            withContext(NonCancellable) {
                runCatching {
                    withContext(Dispatchers.Main) {
                        isFinished = true
                        mainHandler.removeCallbacksAndMessages(null)
                        pendingWebView?.let { destroyExportWebView(it) }
                    }
                }.exceptionOrNull()?.let { cleanupError ->
                    if (cleanupError !== error && error.suppressedExceptions.none { it === cleanupError }) error.addSuppressed(cleanupError)
                }
            }
            throw error
        }
    }

    fun createExportWebView(): WebView = WebView(context).apply {
        // 本地脚注仍需 JavaScript，正文已单独清洗；不授予网络、文件或内容提供器访问。
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        settings.blockNetworkLoads = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = false
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        setBackgroundColor(android.graphics.Color.WHITE)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
    }

    fun injectExportFootnoteScript(webView: WebView, onInjected: () -> Unit) {
        val jsCode = context.assets
            .open("footnotes.js")
            .bufferedReader()
            .use { it.readText() }
        if (jsCode.isBlank()) {
            onInjected()
            return
        }

        runCatching {
            webView.evaluateJavascript(jsCode) {
                onInjected()
            }
        }.onFailure { error ->
            AppLog.e("ArticleViewModel", "Failed to inject export footnotes", error)
            onInjected()
        }
    }

    fun measureAndLayoutExportWebView(webView: WebView, widthPx: Int, heightPx: Int) {
        val safeHeight = heightPx.coerceAtLeast(1)
        webView.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx.coerceAtLeast(1), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(safeHeight, View.MeasureSpec.EXACTLY),
        )
        webView.layout(0, 0, widthPx.coerceAtLeast(1), safeHeight)
    }

    suspend fun captureExportBitmap(preparedWebView: AndroidPreparedExportWebView, maxHeightPx: Int? = null): Bitmap {
        var pendingBitmap: Bitmap? = null
        try {
            return withContext(Dispatchers.Main) {
                val rawWidth = preparedWebView.viewportWidthPx.coerceAtLeast(1)
                val rawHeight = preparedWebView.contentHeightPx.coerceAtLeast(1)
                val scale = ARTICLE_EXPORT_DPI / context.resources.displayMetrics.densityDpi
                    .coerceAtLeast(1)
                    .toFloat()
                val bitmapWidth = (rawWidth * scale).roundToInt().coerceAtLeast(1)
                val bitmapHeight = (rawHeight * scale).roundToInt().coerceAtLeast(1)

                if (maxHeightPx != null && bitmapHeight > maxHeightPx) throw ExcerptTooLongException()
                check(bitmapWidth <= 32766 && bitmapHeight <= 32766) { DomainStrings.exportTooLarge }
                check(bitmapWidth.toLong() * bitmapHeight * 4L <= 128L * 1024 * 1024) { DomainStrings.exportTooLarge }

                Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888).also { bitmap ->
                    pendingBitmap = bitmap
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(android.graphics.Color.WHITE)
                    canvas.scale(
                        bitmapWidth.toFloat() / rawWidth.toFloat(),
                        bitmapHeight.toFloat() / rawHeight.toFloat(),
                    )
                    preparedWebView.webView.draw(canvas)
                }
            }
        } catch (error: Throwable) {
            runCatching { pendingBitmap?.recycle() }.exceptionOrNull()?.let { cleanupError ->
                if (cleanupError !== error && error.suppressedExceptions.none { it === cleanupError }) error.addSuppressed(cleanupError)
            }
            throw error
        }
    }

    suspend fun destroyExportWebView(webView: WebView) {
        withContext(Dispatchers.Main) {
            val stopError = runCatching { webView.stopLoading() }.exceptionOrNull()
            val destroyed = runCatching { webView.destroy() }
            if (stopError != null) {
                destroyed.exceptionOrNull()?.let { destroyError ->
                    if (destroyError !== stopError && stopError.suppressedExceptions.none { it === destroyError }) stopError.addSuppressed(destroyError)
                }
                throw stopError
            }
            destroyed.getOrThrow()
        }
    }
}

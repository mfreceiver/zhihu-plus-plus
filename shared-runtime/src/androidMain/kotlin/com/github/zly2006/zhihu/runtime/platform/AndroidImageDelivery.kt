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

package com.github.zly2006.zhihu.runtime.platform

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.util.AppLog
import com.github.zly2006.zhihu.util.resolveArticleExportImageMimeType
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream
import java.util.UUID

suspend fun saveBitmapToGallery(
    context: Context,
    displayName: String,
    bitmap: Bitmap,
    accountClient: ZhihuAccountClient,
    shouldCommit: () -> Boolean = { true },
) {
    val temporary = File.createTempFile("export_", ".jpg", context.cacheDir)
    try {
        temporary.outputStream().use {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) throw IllegalStateException(DomainStrings.imageEncodeFailed)
        }
        saveImageToMediaStore(context, displayName, "image/jpeg", Environment.DIRECTORY_PICTURES + "/Zhihu++", {
            currentCoroutineContext().ensureActive()
            if (!accountClient.isCurrent || !shouldCommit()) throw CancellationException(DomainStrings.accountChangedReopen)
        }) { output -> temporary.inputStream().use { it.copyTo(output) } }
    } finally {
        temporary.delete()
    }
}

private suspend fun saveDownloadedImageToGallery(
    context: Context,
    imageUrl: String,
    contentTypeHeader: String?,
    displayName: String,
    bytes: ByteArray,
) {
    saveImageToMediaStore(
        context = context,
        displayName = displayName,
        mimeType = resolveArticleExportImageMimeType(
            contentTypeHeader = contentTypeHeader,
            imageUrl = imageUrl,
            imageBytes = bytes,
        ),
        relativePath = Environment.DIRECTORY_PICTURES,
    ) { outputStream ->
        outputStream.write(bytes)
    }
}

private fun safeImageFileName(name: String): String = name
    .substringAfterLast('/')
    .substringAfterLast('\\')
    .replace("..", "_")
    .map { if (it.isISOControl() || it in ":*?\"<>|/\\") '_' else it }
    .joinToString("")
    .trim { it == '.' || it.isWhitespace() }
    .ifEmpty { "image.jpg" }

private fun truncateUtf8(text: String, maxBytes: Int): String {
    var bytes = 0
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val charCount = Character.charCount(cp)
        val cpBytes = text.substring(i, i + charCount).encodeToByteArray().size
        if (bytes + cpBytes > maxBytes) break
        out.appendCodePoint(cp)
        bytes += cpBytes
        i += charCount
    }
    return out.toString()
}

private suspend fun saveImageToMediaStore(
    context: Context,
    displayName: String,
    mimeType: String,
    relativePath: String,
    checkCommit: suspend () -> Unit = {},
    writeImage: (OutputStream) -> Unit,
) {
    checkCommit()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        @Suppress("DEPRECATION")
        val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), relativePath.removePrefix(Environment.DIRECTORY_PICTURES).trimStart('/'))
        check(directory.isDirectory || directory.mkdirs()) { DomainStrings.mediaCreateFailed }
        val id = UUID.randomUUID().toString()
        val temporary = File(directory, ".pending_$id")
        val safeName = safeImageFileName(displayName)
        val extension = safeName.substringAfterLast('.', "").take(16).let { if (it.isEmpty()) "" else ".$it" }
        val maxBaseBytes = (200 - id.length - 1 - extension.encodeToByteArray().size).coerceAtLeast(8)
        val base = truncateUtf8(safeName.substringBeforeLast('.', safeName), maxBaseBytes).ifEmpty { "image" }
        val finalFile = File(directory, "${base}_$id$extension")
        require(finalFile.canonicalFile.parentFile == directory.canonicalFile) { DomainStrings.mediaCreateFailed }
        try {
            temporary.outputStream().use(writeImage)
            checkCommit()
            check(temporary.renameTo(finalFile)) { DomainStrings.mediaWriteFailed }
            MediaScannerConnection.scanFile(context, arrayOf(finalFile.absolutePath), arrayOf(mimeType), null)
        } catch (error: Throwable) {
            withContext(NonCancellable) {
                runCatching { if (temporary.exists() && !temporary.delete()) error("Failed to delete temporary image") }
                    .onFailure { error.addSuppressed(it) }
            }
            throw error
        }
        return
    }
    val contentValues = ContentValues().apply {
        put(MediaColumns.DISPLAY_NAME, displayName)
        put(MediaColumns.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaColumns.IS_PENDING, 1)
        }
    }

    val resolver = context.contentResolver
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    val imageUri = resolver.insert(collection, contentValues)
        ?: throw IllegalStateException(DomainStrings.mediaCreateFailed)

    try {
        checkCommit()
        resolver.openOutputStream(imageUri)?.use(writeImage)
            ?: throw IllegalStateException(DomainStrings.mediaWriteFailed)

        checkCommit()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            contentValues.clear()
            contentValues.put(MediaColumns.IS_PENDING, 0)
            checkCommit()
            if (resolver.update(imageUri, contentValues, null, null) != 1) throw IllegalStateException(DomainStrings.mediaWriteFailed)
        }
    } catch (e: Throwable) {
        withContext(NonCancellable) {
            runCatching { resolver.delete(imageUri, null, null) }
                .onSuccess { if (it != 1) AppLog.w("ImageDelivery", "MediaStore cleanup left an image record: $imageUri") }
                .onFailure { e.addSuppressed(it) }
        }
        throw e
    }
}

suspend fun saveImageToGallery(
    context: Context,
    accountClient: ZhihuAccountClient,
    imageUrl: String,
) = accountClient.withCurrentOwnerOperation {
    val userMessages = androidUserMessageSink(context)
    try {
        val response = accountClient.httpClient().get(imageUrl)
        val bytes = response.readRawBytes()
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        val fileName = safeImageFileName(imageUrl.toUri().lastPathSegment ?: "image.jpg")
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
        saveDownloadedImageToGallery(
            context = context,
            imageUrl = imageUrl,
            contentTypeHeader = response.headers[HttpHeaders.ContentType],
            displayName = fileName,
            bytes = bytes,
        )
        userMessages.showShortMessage(DomainStrings.imageSaved)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        userMessages.showShortMessage(DomainStrings.imageSaveFailed(e.message.orEmpty()))
    }
}

/**
 * 分享图片
 * 图片临时保存到 externalCacheDir/share_images/，应用启动时自动清空
 */
suspend fun shareImage(
    context: Context,
    accountClient: ZhihuAccountClient,
    imageUrl: String,
) = accountClient.withCurrentOwnerOperation {
    val userMessages = androidUserMessageSink(context)
    try {
        val response = accountClient.httpClient().get(imageUrl)
        val bytes = response.readRawBytes()
        shareJpeg(context, accountClient) { it.write(bytes) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        userMessages.showShortMessage(DomainStrings.imageShareFailed(e.message.orEmpty()))
    }
}

/**
 * 清空分享图片缓存目录
 */
fun clearShareImageCache(context: Context) {
    File(context.externalCacheDir, "share_images").deleteRecursively()
}

/** 将生成或下载的 JPEG 临时交给系统分享面板。 */
suspend fun shareJpeg(
    context: Context,
    accountClient: ZhihuAccountClient,
    filePrefix: String = "share_",
    shouldCommit: () -> Boolean = { true },
    write: (OutputStream) -> Unit,
) {
    currentCoroutineContext().ensureActive()
    if (!accountClient.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
    var target: File? = null
    var launched = false
    try {
        withContext(Dispatchers.IO) {
            val shareDir = File(context.externalCacheDir, "share_images").apply { mkdirs() }
            val safePrefix = filePrefix.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(32).padEnd(3, '_')
            target = File.createTempFile(safePrefix, ".jpg", shareDir)
            requireNotNull(target).outputStream().use(write)
        }
        val imageUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", requireNotNull(target))
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_STREAM, imageUri)
            type = "image/jpeg"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        currentCoroutineContext().ensureActive()
        if (!accountClient.isCurrent || !shouldCommit()) throw CancellationException(DomainStrings.accountChangedReopen)
        val chooser = Intent.createChooser(shareIntent, DomainStrings.shareImage)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(chooser)
            launched = true
        } catch (error: ActivityNotFoundException) {
            throw IllegalStateException(WidgetsStrings.systemShareFailed, error)
        }
    } finally {
        if (!launched && target != null) {
            runCatching { if (!target!!.delete() && target!!.exists()) AppLog.w("ImageDelivery", "Failed to delete temporary share image") }
                .onFailure { AppLog.w("ImageDelivery", "Failed to clean up temporary share image", it) }
        }
    }
}

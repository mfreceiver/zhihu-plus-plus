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

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.saveBitmapToGallery
import com.github.zly2006.zhihu.runtime.platform.shareJpeg
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.components.AppButton
import com.github.zly2006.zhihu.ui.components.AppCard
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppOutlinedButton
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.AppWindowDialog
import com.github.zly2006.zhihu.ui.components.LocalAppOverlayVisibility
import com.github.zly2006.zhihu.viewmodel.ArticleExportPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 在主线程管理整张导出位图的所有权及交付状态。 */
internal class ImageExportSession {
    var bitmap by mutableStateOf<Bitmap?>(null)
        private set
    var isDelivering by mutableStateOf(false)
        private set

    @Volatile
    var isDisposed = false
        private set

    @Volatile
    private var closeRequested = false
    private var onCloseSettled: (() -> Unit)? = null
    private var recycleOnFinish = false
    var deliveryJob: Job? = null
    val deliveryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val canCommit: Boolean get() = !isDisposed && !closeRequested

    fun requestClose(onSettled: () -> Unit) {
        closeRequested = true
        if (isDelivering) onCloseSettled = onSettled else onSettled()
    }

    fun attachBitmap(value: Bitmap): Boolean {
        if (isDisposed) {
            value.recycle()
            return false
        }
        check(bitmap == null)
        bitmap = value
        return true
    }

    fun tryBeginDelivery(): Boolean {
        if (bitmap == null || !canCommit || isDelivering) return false
        isDelivering = true
        return true
    }

    fun endDelivery() {
        if (!isDelivering) return
        deliveryJob = null
        isDelivering = false
        if (recycleOnFinish) recycle()
        onCloseSettled?.also {
            onCloseSettled = null
            it()
        }
    }

    fun dispose() {
        isDisposed = true
        onCloseSettled = null
        deliveryJob?.cancel()
        if (isDelivering) recycleOnFinish = true else recycle()
    }

    private fun recycle() {
        bitmap?.recycle()
        bitmap = null
    }
}

/** 保存时才申请旧版 Android 公共目录权限。 */
internal suspend fun ensureImageSavePermission(context: Context): ArticleExportPermission = withContext(Dispatchers.Main) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    ) {
        return@withContext ArticleExportPermission.Granted
    }
    val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext?.takeUnless { base -> base === it } }
        .filterIsInstance<Activity>()
        .firstOrNull() ?: return@withContext ArticleExportPermission.Denied
    ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 1001)
    ArticleExportPermission.RequestStarted
}

/** 展示生成中的图片，并将保存与分享绑定到创建预览时的账号。 */
@Composable
internal fun ImageExportPreview(
    session: ImageExportSession,
    owner: ZhihuAccountClient,
    fileName: String,
    savedMessage: String,
    showSourceHint: Boolean,
    onEdit: (() -> Unit)? = null,
    widthControl: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val bitmap = session.bitmap

    fun deliver(share: Boolean) {
        if (!session.tryBeginDelivery()) return
        val image = session.bitmap ?: return
        val job = session.deliveryScope.launch(start = CoroutineStart.LAZY) {
            try {
                owner.withCurrentOwnerOperation {
                    if (share) {
                        shareJpeg(context, owner, filePrefix = fileName.substringBeforeLast('.').take(24), shouldCommit = { session.canCommit }) {
                            check(image.compress(Bitmap.CompressFormat.JPEG, 95, it)) { DomainStrings.imageEncodeFailed }
                        }
                    } else {
                        when (ensureImageSavePermission(context)) {
                            ArticleExportPermission.RequestStarted -> {
                                androidUserMessageSink(context).showShortMessage(DomainStrings.imagePermission)
                                return@withCurrentOwnerOperation
                            }

                            ArticleExportPermission.Denied -> {
                                androidUserMessageSink(context).showShortMessage(DomainStrings.photosPermissionDenied)
                                return@withCurrentOwnerOperation
                            }

                            ArticleExportPermission.Granted -> {}
                        }
                        if (!owner.isCurrent) throw CancellationException(DomainStrings.accountChangedReopen)
                        withContext(Dispatchers.IO) {
                            saveBitmapToGallery(context, fileName, image, owner) { session.canCommit }
                            withContext(NonCancellable + Dispatchers.Main) {
                                if (!session.isDisposed) androidUserMessageSink(context).showShortMessage(savedMessage)
                            }
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = if (share) DomainStrings.imageShareFailed(error.message.orEmpty()) else DomainStrings.imageSaveFailed(error.message.orEmpty())
                if (!session.isDisposed) androidUserMessageSink(context).showShortMessage(message)
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { session.endDelivery() }
            }
        }
        session.deliveryJob = job
        job.invokeOnCompletion {
            Handler(Looper.getMainLooper()).post {
                if (session.deliveryJob === job && session.isDelivering) session.endDelivery()
            }
        }
        job.start()
    }
    if (!LocalAppOverlayVisibility.current()) return
    AppWindowDialog(onDismissRequest = onEdit ?: onDismiss) {
        val skin = LocalAppSkinTokens.current
        BoxWithConstraints {
            AppCard(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.9f), containerColor = skin.surface) {
                Row(Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                    if (onEdit != null) {
                        AppTextButton(ContentStrings.backToEdit, onEdit, Modifier.weight(1f), enabled = !session.isDelivering)
                    } else {
                        Text(WidgetsStrings.imagePreview, Modifier.weight(1f), style = skin.title4, color = skin.onSurfaceVariantSummary)
                    }
                    AppTextButton(WidgetsStrings.close, onDismiss)
                }
                if (bitmap == null) {
                    AppSpinner(Modifier.align(Alignment.CenterHorizontally).padding(AppDimens.Space16))
                    Text(WidgetsStrings.creatingExcerpt, Modifier.align(Alignment.CenterHorizontally), color = skin.onSurfaceVariantSummary)
                } else {
                    PreviewTiles(bitmap, showSourceHint, Modifier.weight(1f, fill = false))
                }
                if (widthControl != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = AppDimens.Space16),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(ContentStrings.exportImageWidth, Modifier.padding(end = AppDimens.Space8), style = skin.footnote1)
                        widthControl()
                    }
                }
                val enabled = bitmap != null && !session.isDelivering
                Row(Modifier.fillMaxWidth().padding(AppDimens.Space16), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space12)) {
                    AppOutlinedButton(WidgetsStrings.saveImage, { deliver(false) }, Modifier.weight(1f), enabled)
                    AppButton(WidgetsStrings.shareImage, { deliver(true) }, Modifier.weight(1f), enabled)
                }
            }
        }
    }
}

@Composable
private fun PreviewTiles(bitmap: Bitmap, showSourceHint: Boolean, modifier: Modifier) {
    val skin = LocalAppSkinTokens.current
    val scroll = rememberLazyListState()
    var showHint by remember(bitmap) { mutableStateOf(showSourceHint) }
    LaunchedEffect(scroll.isScrollInProgress) {
        if (scroll.isScrollInProgress) showHint = false
    }
    Box(
        modifier
            .padding(horizontal = AppDimens.Space12)
            .clip(RoundedCornerShape(AppDimens.Space12))
            .background(skin.surfaceContainer),
    ) {
        // 仅为可见区域创建切片，避免长图超过 GPU 纹理高度。
        LazyColumn(state = scroll) {
            val rows = 1536
            items((bitmap.height + rows - 1) / rows) { index ->
                if (bitmap.isRecycled) return@items
                val tile = remember(bitmap, index) {
                    val top = index * rows
                    Bitmap.createBitmap(bitmap, 0, top, bitmap.width, minOf(rows, bitmap.height - top)).asImageBitmap()
                }
                Image(tile, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            }
        }
        AnimatedVisibility(
            visible = showHint && scroll.canScrollForward,
            modifier = Modifier.align(Alignment.BottomCenter).padding(AppDimens.Space12),
        ) {
            Text(
                WidgetsStrings.scrollToSource,
                color = skin.onSurfaceVariantSummary,
                style = skin.footnote2,
                modifier = Modifier
                    .background(skin.surface.copy(alpha = 0.94f), RoundedCornerShape(AppDimens.Space12))
                    .padding(AppDimens.Space12),
            )
        }
    }
}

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

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.platform.androidUserMessageSink
import com.github.zly2006.zhihu.runtime.platform.shareJpeg
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
actual fun ExcerptImagePreview(text: String, source: ExcerptSource?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val owner = rememberZhihuAccountStore().client
    val scope = rememberCoroutineScope()
    var image by remember(text, source, owner) { mutableStateOf<Bitmap?>(null) }
    var sharing by remember { mutableStateOf(false) }
    LaunchedEffect(text, source, owner) {
        image = try {
            owner.withCurrentOwnerOperation {
                val avatar = source?.avatarUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(192, 192)
                        .allowHardware(false)
                        .build()
                    val result = withTimeoutOrNull(3000) { SingletonImageLoader.get(context).execute(request) }
                    (result as? SuccessResult)?.image?.toBitmap()
                }
                withContext(Dispatchers.Default) { renderExcerpt(text, source, avatar) }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            androidUserMessageSink(context).showShortMessage(DomainStrings.imageExportFailed(error.message.orEmpty()))
            onDismiss()
            return@LaunchedEffect
        }
        if (image == null) {
            androidUserMessageSink(context).showShortMessage(WidgetsStrings.excerptTooLong)
            onDismiss()
        }
    }
    val bitmap = image
    DisposableEffect(bitmap) {
        onDispose {
            // 压缩中关闭时，后台任务仍持有像素，交由运行时在编码结束后回收。
            if (!sharing) bitmap?.recycle()
        }
    }
    ImageExportPreview(bitmap, WidgetsStrings.shareImage, onDismiss, !sharing, showSourceHint = source != null) {
        if (bitmap == null) return@ImageExportPreview
        sharing = true
        scope.launch {
            try {
                owner.withCurrentOwnerOperation {
                    shareJpeg(context, owner) {
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) { DomainStrings.imageEncodeFailed }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                androidUserMessageSink(context).showShortMessage(DomainStrings.imageShareFailed(error.message.orEmpty()))
            } finally {
                sharing = false
            }
        }
    }
}

@Composable
fun ImageExportPreview(
    bitmap: Bitmap?,
    action: String,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
    showSourceHint: Boolean = false,
    onConfirm: () -> Unit,
) {
    if (!LocalAppOverlayVisibility.current()) return
    AppWindowDialog(onDismissRequest = onDismiss) {
        val skin = LocalAppSkinTokens.current
        BoxWithConstraints {
            AppCard(Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.9f), containerColor = skin.surface) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(WidgetsStrings.imagePreview, Modifier.weight(1f), style = skin.title4, color = skin.onSurfaceVariantSummary)
                    AppTextButton(WidgetsStrings.cancel, onDismiss)
                }
                if (bitmap == null) {
                    AppSpinner(Modifier.align(Alignment.CenterHorizontally).padding(AppDimens.Space16))
                    Text(WidgetsStrings.creatingExcerpt, Modifier.align(Alignment.CenterHorizontally), color = skin.onSurfaceVariantSummary)
                } else {
                    PreviewTiles(bitmap, showSourceHint, Modifier.weight(1f, fill = false))
                }
                AppButton(action, onConfirm, Modifier.fillMaxWidth().padding(AppDimens.Space16), enabled && bitmap != null)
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
                modifier = Modifier.background(skin.surface.copy(alpha = 0.94f), RoundedCornerShape(AppDimens.Space12))
                    .padding(AppDimens.Space12),
            )
        }
    }
}

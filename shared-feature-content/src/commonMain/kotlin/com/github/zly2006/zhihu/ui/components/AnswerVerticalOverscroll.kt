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

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel.CachedAnswerContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atanh
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.tanh

/**
 * 上下 overscroll 切换回答容器。
 * 当内容滚动到顶部/底部边界后继续滑动，显示预览卡片并提供切换。
 * 预览卡片固定在正文视口边缘，正文移开时露出卡片；页面栏位不跟随位移。
 *
 * 达到门槛并松手后正文停在偏移位置交给整页转场；切换最终没有发生时由 [onNavigatePrevious] /
 * [onNavigateNext] 收到的回调把正文复位，未提交的手势由容器自己复位。
 *
 * @param onNavigatePrevious 发起切换到上一个回答；参数用于切换失败或被拒绝时复位正文。
 * @param onNavigateNext 发起切换到下一个回答；参数用于切换失败或被拒绝时复位正文。
 */
@Composable
fun AnswerVerticalOverscroll(
    previousAnswer: CachedAnswerContent?,
    nextAnswer: CachedAnswerContent?,
    onNavigatePrevious: (onAborted: () -> Unit) -> Unit,
    onNavigateNext: (onAborted: () -> Unit) -> Unit,
    isAtTop: () -> Boolean,
    isAtBottom: () -> Boolean,
    scrollState: ScrollState,
    viewportPadding: PaddingValues,
    containerColor: Color,
    answerSwitchSensitivity: Float = DEFAULT_ANSWER_SWITCH_SENSITIVITY,
    isContentNonScrollable: Boolean = scrollState.maxValue == 0,
    onOverscrollOffsetChange: (Float) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    val maxOverscrollPx = with(density) { MAX_OVERSCROLL_DP.dp.toPx() }
    val triggerThresholdPx = with(density) {
        (TRIGGER_THRESHOLD_DP / normalizedAnswerSwitchSensitivity(answerSwitchSensitivity)).dp.toPx()
    }
    val overscrollOffset = rememberAnswerOverscroll(maxOverscrollPx, triggerThresholdPx)
    val currentOnOverscrollOffsetChange by rememberUpdatedState(onOverscrollOffsetChange)
    LaunchedEffect(overscrollOffset) {
        snapshotFlow { overscrollOffset.value }.collect { currentOnOverscrollOffsetChange(it) }
    }
    val currentCanGoPrevious by rememberUpdatedState(previousAnswer != null)
    val currentCanGoNext by rememberUpdatedState(nextAnswer != null)
    val currentOnNavigatePrevious by rememberUpdatedState(onNavigatePrevious)
    val currentOnNavigateNext by rememberUpdatedState(onNavigateNext)
    val currentAtTop by rememberUpdatedState(isAtTop)
    val currentAtBottom by rememberUpdatedState(isAtBottom)
    val nestedScrollConnection = remember(overscrollOffset, isContentNonScrollable) {
        object : NestedScrollConnection {
            var touchDelta = 0f
            var consumeTouchFling = false

            /** UserInput 包含滚轮；只可使用本次触摸移动中正文尚未消耗的同向位移。 */
            fun contactDelta(available: Offset, source: NestedScrollSource): Float =
                if (source == NestedScrollSource.UserInput && !isContentNonScrollable) {
                    available.y.coerceIn(minOf(0f, touchDelta), maxOf(0f, touchDelta))
                } else {
                    0f
                }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = contactDelta(available, source)
                val raw = overscrollOffset.raw
                if (raw * delta >= 0f) return Offset.Zero
                val used = delta.coerceIn(-abs(raw), abs(raw))
                overscrollOffset.dragBy(used, currentCanGoPrevious, currentCanGoNext)
                touchDelta -= used
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = contactDelta(available, source)
                if (source == NestedScrollSource.UserInput) touchDelta = 0f
                if (delta == 0f) return Offset.Zero
                val previous = currentCanGoPrevious && currentAtTop()
                val next = currentCanGoNext && currentAtBottom()
                return if (overscrollOffset.dragBy(delta, previous, next)) {
                    Offset(0f, delta)
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!consumeTouchFling) return Velocity.Zero
                consumeTouchFling = false
                return available
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerColor)
            .clipToBounds()
            .nestedScroll(nestedScrollConnection)
            .pointerInput(overscrollOffset, isContentNonScrollable, window.isWindowFocused) {
                if (!window.isWindowFocused) return@pointerInput
                detectAnswerSwipe(
                    orientation = Orientation.Vertical,
                    pass = PointerEventPass.Initial,
                    onDrag = { delta ->
                        nestedScrollConnection.consumeTouchFling = false
                        if (isContentNonScrollable) {
                            overscrollOffset.dragBy(delta, currentCanGoPrevious, currentCanGoNext)
                        } else {
                            nestedScrollConnection.touchDelta = delta
                            false
                        }
                    },
                    onFinish = { released ->
                        nestedScrollConnection.touchDelta = 0f
                        val commit = released && window.isWindowFocused
                        nestedScrollConnection.consumeTouchFling = commit && !isContentNonScrollable && overscrollOffset.raw != 0f
                        // 只有该方向确有相邻回答才算提交，其余情况由 finish 当场复位。
                        val offset = overscrollOffset.finish(commit) { shift ->
                            if (shift > 0f) currentCanGoPrevious else currentCanGoNext
                        }
                        if (offset > 0) currentOnNavigatePrevious { overscrollOffset.reboundToRest() }
                        if (offset < 0) currentOnNavigateNext { overscrollOffset.reboundToRest() }
                    },
                )
            },
    ) {
        val direction by remember(overscrollOffset) {
            derivedStateOf {
                val shift = overscrollOffset.value.roundToInt()
                when {
                    shift > 0 -> AnswerPreviewDirection.Previous
                    shift < 0 -> AnswerPreviewDirection.Next
                    else -> null
                }
            }
        }
        val showPrevious = direction == AnswerPreviewDirection.Previous
        val preview = if (showPrevious) previousAnswer else nextAnswer
        if (direction != null && preview != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(viewportPadding)
                    .drawWithContent {
                        // 只绘制正文让出的区域，透明背景不需要再覆盖一层不透明矩形。
                        val shift = overscrollOffset.value.roundToInt().toFloat()
                        val top = if (shift < 0f) maxOf(0f, size.height + shift) else 0f
                        val bottom = if (shift > 0f) minOf(shift, size.height) else size.height
                        if (shift != 0f && top < bottom) {
                            clipRect(top = top, bottom = bottom) { this@drawWithContent.drawContent() }
                        }
                    },
            ) {
                AnswerPreviewCard(
                    authorName = preview.authorName,
                    excerpt = preview.title,
                    avatarUrl = preview.authorAvatarUrl,
                    label = if (showPrevious) ContentStrings.previousAnswerFrom(preview.sourceLabel) else ContentStrings.nextAnswerFrom(preview.sourceLabel),
                    icon = if (showPrevious) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                    isTriggered = overscrollOffset.atThreshold,
                    reverseLayout = !showPrevious,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(if (showPrevious) Alignment.TopCenter else Alignment.BottomCenter)
                        .padding(vertical = AppDimens.Space8),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, overscrollOffset.value.roundToInt()) }
                .drawWithContent {
                    val shift = overscrollOffset.value.roundToInt().toFloat()
                    if (shift == 0f) {
                        drawContent()
                    } else {
                        // 在顶栏下方和底栏上方之间裁剪正文，外层实色背景避免玻璃底栏透底。
                        val top = viewportPadding.calculateTopPadding().roundToPx() - minOf(0f, shift)
                        val bottom = size.height - viewportPadding.calculateBottomPadding().roundToPx() - maxOf(0f, shift)
                        if (top < bottom) {
                            clipRect(top = top, bottom = bottom) {
                                drawRect(containerColor)
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
private fun AnswerPreviewCard(
    authorName: String,
    excerpt: String,
    avatarUrl: String,
    label: String,
    icon: ImageVector,
    isTriggered: Boolean,
    reverseLayout: Boolean,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (isTriggered) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isTriggered) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .padding(horizontal = AppDimens.PageHorizontalPadding)
            .clip(RoundedCornerShape(AppDimens.Space16))
            .background(bgColor)
            .padding(
                start = AppDimens.Space12,
                end = AppDimens.Space12,
                top = if (reverseLayout) AppDimens.Space12 else AppDimens.Space4,
                bottom = if (reverseLayout) AppDimens.Space4 else AppDimens.Space12,
            ),
    ) {
        val labelRow: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(AppDimens.IconSizeSmall),
                )
                Spacer(Modifier.width(AppDimens.Space4))
                Text(
                    text = if (isTriggered) ContentStrings.releaseToSwitch else label,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                    fontWeight = if (isTriggered) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val authorRow: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (avatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = ContentStrings.avatar,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (authorName.isNotEmpty()) {
                        Text(
                            text = authorName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor,
                        )
                    }
                    if (excerpt.isNotEmpty()) {
                        Text(
                            text = excerpt,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.7f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
        }
        Column {
            if (reverseLayout) {
                authorRow()
                Spacer(Modifier.height(8.dp))
                labelRow()
            } else {
                labelRow()
                Spacer(Modifier.height(8.dp))
                authorRow()
            }
        }
    }
}

private const val MAX_OVERSCROLL_DP = 200f
private const val TRIGGER_THRESHOLD_DP = 80f
private const val DAMPING_FACTOR = 1.2f

/** 鼠标不占有手势；Compose 的 cancel 是已消费的 up，不能按一次真实松手提交。 */
internal suspend fun PointerInputScope.detectAnswerSwipe(
    orientation: Orientation,
    pass: PointerEventPass,
    onDrag: (Float) -> Boolean,
    onFinish: (released: Boolean) -> Unit,
) {
    val vertical = orientation == Orientation.Vertical
    awaitEachGesture {
        var down: PointerInputChange
        do {
            down = awaitFirstDown(requireUnconsumed = false, pass = pass)
        } while (
            currentEvent.type != PointerEventType.Press ||
            (down.type != PointerType.Touch && down.type != PointerType.Stylus)
        )
        var started = false
        var released = false
        try {
            while (true) {
                val event = awaitPointerEvent(pass)
                val change = event.changes.singleOrNull() ?: break
                if (change.id != down.id || change.type != down.type || change.isConsumed) break
                if (!change.pressed) {
                    released = event.type == PointerEventType.Release && change.changedToUp()
                    break
                }
                if (event.type != PointerEventType.Move) break
                val delta = if (started) {
                    val movement = change.positionChange()
                    if (vertical) movement.y else movement.x
                } else {
                    val total = change.position - down.position
                    val along = if (vertical) total.y else total.x
                    val across = if (vertical) total.x else total.y
                    if (abs(across) > viewConfiguration.touchSlop && abs(across) >= abs(along)) break
                    if (abs(along) <= viewConfiguration.touchSlop) continue
                    started = true
                    along - sign(along) * viewConfiguration.touchSlop
                }
                if (delta != 0f && onDrag(delta)) change.consume()
            }
        } finally {
            onFinish(released)
        }
    }
}

@Composable
internal fun rememberAnswerOverscroll(maxPx: Float, thresholdPx: Float): AnswerOverscrollState {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    return remember(maxPx, thresholdPx, scope, haptics) {
        AnswerOverscrollState(maxPx, thresholdPx, scope) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    }
}

internal enum class AnswerPreviewDirection { Previous, Next }

/** 手势位移同步更新以判断真实松手时的位置；只有回弹使用动画。 */
internal class AnswerOverscrollState(
    private val maxPx: Float,
    private val thresholdPx: Float,
    private val scope: CoroutineScope,
    private val onThreshold: () -> Unit,
) {
    var raw = 0f
        private set
    var value by mutableFloatStateOf(0f)
        private set
    var isDragging by mutableStateOf(false)
        private set
    val atThreshold by derivedStateOf { abs(value) >= thresholdPx }
    private var rebound: Job? = null

    fun dragBy(delta: Float, previous: Boolean, next: Boolean): Boolean {
        if (delta == 0f || (raw == 0f && ((delta > 0f && !previous) || (delta < 0f && !next)))) return false
        rebound?.cancel()
        rebound = null
        val wasReady = isDragging && atThreshold
        // 正文还在复位或停在已提交的偏移上时，从可见位置继续跟随手指，避免跳回零点。
        if (raw == 0f && value != 0f) {
            raw = maxPx * DAMPING_FACTOR * atanh((value / maxPx).coerceIn(-0.99f, 0.99f))
        }
        raw += delta
        if ((raw > 0f && !previous) || (raw < 0f && !next)) raw = 0f
        isDragging = true
        value = maxPx * tanh(raw / (maxPx * DAMPING_FACTOR))
        if (!wasReady && atThreshold) onThreshold()
        return true
    }

    /**
     * 手势结束。[released] 为真实松手，[shouldCommit] 判断沿当前偏移的方向能否发起切换。
     *
     * 返回非零偏移表示已提交切换：正文停在原处交给整页转场，不再叠加回弹；调用方必须在切换失败、
     * 被拒绝或最终没有换页时调用 [reboundToRest]。未松手、未达门槛或该方向不能切换时在此直接复位。
     */
    fun finish(released: Boolean, shouldCommit: (offset: Float) -> Boolean): Float {
        if (!isDragging) return 0f
        isDragging = false
        raw = 0f
        val offset = value
        if (released && abs(offset) >= thresholdPx && shouldCommit(offset)) return offset
        reboundToRest(if (released) Spring.DampingRatioMediumBouncy else Spring.DampingRatioLowBouncy)
        return 0f
    }

    /**
     * 把正文平滑复位到原位；已在原位时不产生动画。
     *
     * [dampingRatio] 越小过冲越少。手势被取消或切换最终没有发生时从较大的偏移复位，默认取较低过冲，
     * 避免正文越过原位、露出另一侧的预览。
     */
    fun reboundToRest(dampingRatio: Float = Spring.DampingRatioLowBouncy) {
        // 手指仍按住时偏移由这次手势接管，复位留给手势结束处理，避免动画与拖动互相覆盖。
        if (isDragging) return
        rebound?.cancel()
        val offset = value
        if (offset == 0f) {
            rebound = null
            return
        }
        rebound = scope.launch {
            animate(
                offset,
                0f,
                animationSpec = spring(dampingRatio = dampingRatio, stiffness = Spring.StiffnessMedium),
            ) { v, _ -> value = v }
        }
    }
}

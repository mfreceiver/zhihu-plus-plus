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

package com.github.zly2006.zhihu.ui.article

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest

@Stable
internal class ArticleTopBarState(
    private val followBottomBar: State<ArticleBottomBarState?>,
    initialHiddenFraction: Float = 0f,
) {
    internal val independentFraction = Animatable(initialHiddenFraction)
    val hiddenFraction: Float
        get() = followBottomBar.value?.hiddenFraction ?: independentFraction.value

    var heightPx by mutableFloatStateOf(0f)
    internal var isSnapping by mutableStateOf(false)
}

@Composable
internal fun rememberArticleTopBarState(
    scrollState: ScrollState,
    autoHide: Boolean,
    followBottomBar: ArticleBottomBarState?,
): ArticleTopBarState {
    val linkedBar = rememberUpdatedState(followBottomBar)
    val saver = remember {
        Saver<ArticleTopBarState, Float>(
            save = { it.independentFraction.value },
            restore = { ArticleTopBarState(linkedBar, it) },
        )
    }
    val state = rememberSaveable(saver = saver) { ArticleTopBarState(linkedBar) }
    // 联动时直接使用底栏的滚动、吸附和文末回显进度，避免两套动画竞争。
    if (followBottomBar != null) return state

    LaunchedEffect(autoHide) {
        if (!autoHide) state.independentFraction.snapTo(0f)
    }
    LaunchedEffect(scrollState, autoHide) {
        /** 恢复的正文位置是基线，不是一次新滚动。 */
        var previousScroll = scrollState.value
        snapshotFlow { scrollState.value }.collectLatest { currentScroll ->
            val delta = currentScroll - previousScroll
            previousScroll = currentScroll
            if (!state.isSnapping) {
                val height = state.heightPx
                if (currentScroll == 0) {
                    state.independentFraction.snapTo(0f)
                } else if (autoHide && height > 0f && delta != 0) {
                    val hidden = state.independentFraction.value + delta / height
                    state.independentFraction.snapTo(hidden.coerceIn(0f, 1f))
                }
            }
        }
    }

    LaunchedEffect(scrollState, autoHide) {
        snapshotFlow { scrollState.isScrollInProgress }.collectLatest { isScrollInProgress ->
            if (isScrollInProgress || !autoHide || state.heightPx <= 0f) return@collectLatest
            val target = if (state.independentFraction.value > 0.5f) 1f else 0f
            if (target != state.independentFraction.value) {
                try {
                    state.isSnapping = true
                    state.independentFraction.animateTo(target, tween(150))
                } finally {
                    state.isSnapping = false
                }
            }
        }
    }

    return state
}

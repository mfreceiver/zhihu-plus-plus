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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.PathEasing
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavRole
import top.yukonga.miuix.kmp.nav.transition.NavSettlePhase
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

private const val HORIZONTAL_TRANSITION_MILLIS = 300
private const val HORIZONTAL_COMMIT_MILLIS = 260
private const val HORIZONTAL_PARALLAX_FACTOR = 0.25f

private const val VERTICAL_TRANSITION_MILLIS = 260
private const val VERTICAL_PARALLAX_FACTOR = 0.2f

// 不在类加载时创建 Path，离屏宿主到绘制前才注册图形实现。
private val HorizontalSlideEasing by lazy {
    PathEasing(
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
            cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
        },
    )
}

private fun GraphicsLayerScope.applyHorizontalSlide(scope: NavTransitionScope) {
    val depth = scope.relativeDepth
    if (depth > 1f || depth < -1f) {
        alpha = 0f
        return
    }
    val width = scope.layoutSize.width.toFloat()
    val direction = if (scope.layoutDirection == LayoutDirection.Rtl) -1f else 1f

    scaleX = 1f
    scaleY = 1f
    translationY = 0f
    alpha = 1f
    clip = false

    val gesture = scope.gesture
    if (gesture != null) {
        val commit = scope.settle?.takeIf { it.phase == NavSettlePhase.Commit }
        val outgoing = scope.role == NavRole.Outgoing
        val closing = depth < 0f || outgoing || (commit == null && depth == 0f)
        val rawProgress = commit?.let { gesture.progress } ?: if (closing) -depth else 1f - depth
        val progress = rawProgress.coerceIn(0f, 1f)
        val commitFraction = commit?.let {
            HorizontalSlideEasing.transform((it.elapsedMillis / HORIZONTAL_COMMIT_MILLIS.toFloat()).coerceIn(0f, 1f))
        } ?: 0f
        val effective = (progress + (1f - progress) * commitFraction).coerceIn(0f, 1f)
        translationX = if (closing) {
            direction * width * effective
        } else {
            -direction * width * HORIZONTAL_PARALLAX_FACTOR * (1f - effective)
        }
        return
    }

    translationX = when {
        depth > 0f -> -direction * width * HORIZONTAL_PARALLAX_FACTOR * depth
        depth < 0f -> -direction * width * depth
        else -> 0f
    }
}

/** 纯水平滑动转场：编程式跳转与侧滑返回共用，无缩放、无圆角卡片、无纵向偏移和遮罩。 */
internal val SystemStyleNavTransition: NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(HORIZONTAL_TRANSITION_MILLIS, HorizontalSlideEasing),
        commit = NavSettleSpec.Tween(HORIZONTAL_COMMIT_MILLIS, HorizontalSlideEasing),
        cancel = NavSettleSpec.Spring(stiffness = 1500f, dampingRatio = 1f),
    ),
    scrim = { 0f },
) { scope ->
    applyHorizontalSlide(scope)
}

/** 回答切换专用纯垂直滑动转场（无横向位移、无回弹）；侧滑返回手势仍走纯水平滑动。 */
internal val VerticalSlideNavTransition: NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(VERTICAL_TRANSITION_MILLIS, FastOutSlowInEasing),
        commit = NavSettleSpec.Tween(HORIZONTAL_COMMIT_MILLIS, HorizontalSlideEasing),
        cancel = NavSettleSpec.Spring(stiffness = 1500f, dampingRatio = 1f),
    ),
    scrim = { 0f },
) { scope ->
    if (scope.gesture != null) {
        applyHorizontalSlide(scope)
        return@navGraphicsTransition
    }
    val depth = scope.relativeDepth
    if (depth > 1f || depth < -1f) {
        alpha = 0f
        return@navGraphicsTransition
    }
    val height = scope.layoutSize.height.toFloat()
    scaleX = 1f
    scaleY = 1f
    translationX = 0f
    alpha = 1f
    clip = false
    translationY = when {
        depth > 0f -> -height * VERTICAL_PARALLAX_FACTOR * depth
        depth < 0f -> -height * depth
        else -> 0f
    }
}

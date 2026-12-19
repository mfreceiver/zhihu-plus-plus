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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.nav.runtime.NavChange
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavRole
import top.yukonga.miuix.kmp.nav.transition.NavSettlePhase
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitionScope
import top.yukonga.miuix.kmp.nav.transition.navGraphicsTransition

private const val HORIZONTAL_TRANSITION_MILLIS = 260
private const val HORIZONTAL_COMMIT_MILLIS = 240
private const val HORIZONTAL_CANCEL_MILLIS = 200
private const val HORIZONTAL_PARALLAX_FACTOR = 0.2f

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
            FastOutSlowInEasing.transform((it.elapsedMillis / HORIZONTAL_COMMIT_MILLIS.toFloat()).coerceIn(0f, 1f))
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

/** 平滑纯水平滑动转场：编程式跳转与侧滑返回共用，无缩放、无圆角卡片、无纵向偏移和遮罩。 */
internal val SystemStyleNavTransition: NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(HORIZONTAL_TRANSITION_MILLIS, FastOutSlowInEasing),
        commit = NavSettleSpec.Tween(HORIZONTAL_COMMIT_MILLIS, FastOutSlowInEasing),
        cancel = NavSettleSpec.Tween(HORIZONTAL_CANCEL_MILLIS, FastOutSlowInEasing),
    ),
    scrim = { 0f },
) { scope ->
    applyHorizontalSlide(scope)
}

private fun createAnswerSwitchTransition(
    vertical: Boolean,
    next: Boolean,
): NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(ANSWER_SWITCH_TRANSITION_MILLIS, FastOutSlowInEasing),
        commit = NavSettleSpec.Tween(HORIZONTAL_COMMIT_MILLIS, FastOutSlowInEasing),
        cancel = NavSettleSpec.Tween(HORIZONTAL_CANCEL_MILLIS, FastOutSlowInEasing),
    ),
    scrim = { 0f },
) { scope ->
    if (scope.gesture != null || scope.change == NavChange.Pop) {
        applyHorizontalSlide(scope)
        return@navGraphicsTransition
    }
    val depth = scope.relativeDepth
    if (depth > 1f || depth < -1f) {
        alpha = 0f
        return@navGraphicsTransition
    }
    scaleX = 1f
    scaleY = 1f
    alpha = 1f
    clip = false
    val sign = if (next) -1f else 1f
    if (vertical) {
        translationX = 0f
        translationY = sign * scope.layoutSize.height.toFloat() * depth
    } else {
        val dir = if (scope.layoutDirection == LayoutDirection.Rtl) -1f else 1f
        translationX = sign * dir * scope.layoutSize.width.toFloat() * depth
        translationY = 0f
    }
}

private val VerticalNextAnswerSwitchTransition = createAnswerSwitchTransition(vertical = true, next = true)
private val VerticalPreviousAnswerSwitchTransition = createAnswerSwitchTransition(vertical = true, next = false)
private val HorizontalNextAnswerSwitchTransition = createAnswerSwitchTransition(vertical = false, next = true)
private val HorizontalPreviousAnswerSwitchTransition = createAnswerSwitchTransition(vertical = false, next = false)

/** 按轴向与方向返回缓存的回答切换无缝翻页转场；手势与返回统一回退纯水平滑动。 */
internal fun answerSwitchNavTransition(
    vertical: Boolean = true,
    next: Boolean = true,
): NavTransition = when {
    vertical && next -> VerticalNextAnswerSwitchTransition
    vertical -> VerticalPreviousAnswerSwitchTransition
    next -> HorizontalNextAnswerSwitchTransition
    else -> HorizontalPreviousAnswerSwitchTransition
}

/** 回答切换默认垂直下一篇转场；返回与侧滑手势自动走纯水平滑动。 */
internal val VerticalSlideNavTransition: NavTransition = VerticalNextAnswerSwitchTransition

/**
 * 静默移除被替换旧回答条目时使用：0ms 对齐栈顶索引且不产生任何位移，
 * 避免 `[Timeline, A, B] -> [Timeline, B]` 触发 `NavChange.ReplaceAll` 导致页面左偏后回弹。
 * 返回与侧滑手势仍回退纯水平滑动。
 */
internal val SilentStackCleanupNavTransition: NavTransition = navGraphicsTransition(
    motion = NavMotion(
        programmatic = NavSettleSpec.Tween(0, LinearEasing),
        commit = NavSettleSpec.Tween(HORIZONTAL_COMMIT_MILLIS, FastOutSlowInEasing),
        cancel = NavSettleSpec.Tween(HORIZONTAL_CANCEL_MILLIS, FastOutSlowInEasing),
    ),
    scrim = { 0f },
) { scope ->
    if (scope.gesture != null || scope.change == NavChange.Pop) {
        applyHorizontalSlide(scope)
        return@navGraphicsTransition
    }
    scaleX = 1f
    scaleY = 1f
    translationX = 0f
    translationY = 0f
    alpha = if (scope.role == NavRole.Outgoing) 0f else 1f
    clip = false
}

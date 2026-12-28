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

package com.github.zly2006.zhihu.ui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.withFrameNanos
import com.github.zly2006.zhihu.navigation.AnswerSwitchAxis
import com.github.zly2006.zhihu.navigation.AnswerSwitchDirection
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.readingDestinationOrNull
import com.github.zly2006.zhihu.ui.components.ANSWER_SWITCH_TRANSITION_MILLIS
import com.github.zly2006.zhihu.ui.components.appAnswerSwitchTransition
import com.github.zly2006.zhihu.ui.components.appSilentStackCleanupTransition
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.nav.transition.NavTransition

private const val ANSWER_SWITCH_CLEANUP_BUFFER_MILLIS = 60L
private const val ANSWER_SWITCH_CLEANUP_DELAY_MILLIS =
    ANSWER_SWITCH_TRANSITION_MILLIS + ANSWER_SWITCH_CLEANUP_BUFFER_MILLIS

/** 单次回答切换的转场规格，按访问条目 ID 跨 Router 重建保留。 */
internal data class AnswerSwitchSpec(
    /** 切换方向：上一篇或下一篇。 */
    val direction: AnswerSwitchDirection,
    /** 切换轴向：垂直或水平。 */
    val axis: AnswerSwitchAxis,
    /** 所属切换事务序号，避免旧延迟任务误删新事务标记。 */
    val transactionId: Long,
    /** 转场完成后静默移除旧条目阶段：0ms 对齐栈顶索引，不产生位移。 */
    val silentCleanup: Boolean = false,
)

internal fun AnswerSwitchSpec.toNavTransition(): NavTransition =
    if (silentCleanup) {
        appSilentStackCleanupTransition()
    } else {
        appAnswerSwitchTransition(
            vertical = axis == AnswerSwitchAxis.Vertical,
            next = direction == AnswerSwitchDirection.Next,
        )
    }

/**
 * 脱离分栏布局重建的回答切换转场与待清理栈状态。
 * 持有每个导航宿主的待清理旧条目集合与延迟任务，保证快速连滑与任意时刻返回都一致。
 */
internal class AnswerSwitchTransitionState(
    private val coroutineScope: CoroutineScope,
) {
    private class HostCleanupState {
        val pendingReplacedIds = LinkedHashSet<String>()
        val activeSpecIds = LinkedHashSet<String>()
        var cleanupJob: Job? = null
    }

    private val specs = mutableStateMapOf<String, AnswerSwitchSpec>()
    private val cleanupByHost = mutableMapOf<AppNavHost, HostCleanupState>()
    private var nextTransactionId: Long = 0L

    private fun hostState(host: AppNavHost): HostCleanupState =
        cleanupByHost.getOrPut(host) { HostCleanupState() }

    fun specFor(entryId: String): AnswerSwitchSpec? = specs[entryId]

    /** 立即取消延迟任务并静默移除指定宿主上已非栈顶/根页的待清理旧条目，同时清空其转场规格。 */
    fun flushPendingReplaced(host: AppNavHost) {
        val state = cleanupByHost[host] ?: return
        state.cleanupJob?.cancel()
        state.cleanupJob = null
        if (state.pendingReplacedIds.isNotEmpty()) {
            val ids = state.pendingReplacedIds.toList()
            state.pendingReplacedIds.clear()
            for (id in ids) {
                host.removeReplacedEntry(id)
            }
        }
        if (state.activeSpecIds.isNotEmpty()) {
            val specIds = state.activeSpecIds.toList()
            state.activeSpecIds.clear()
            for (id in specIds) {
                specs.remove(id)
            }
        }
    }

    /** 执行回答切换：先清理历史残留，再打开目标并登记对齐转场时长的延迟清理。 */
    fun performSwitch(
        host: AppNavHost,
        previous: String,
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
        openReplacement: () -> Unit,
        onReplaced: (previousId: String, replacementId: String) -> Unit = { _, _ -> },
    ) {
        flushPendingReplaced(host)
        val state = hostState(host)
        val transactionId = ++nextTransactionId
        val spec = AnswerSwitchSpec(
            direction = direction,
            axis = axis,
            transactionId = transactionId,
        )
        specs[previous] = spec
        state.activeSpecIds.add(previous)
        try {
            openReplacement()
        } finally {
            val replacement = host.topEntryId
            if (replacement != null && replacement != previous) {
                specs[replacement] = spec
                state.activeSpecIds.add(replacement)
                state.pendingReplacedIds.add(previous)
                state.cleanupJob = coroutineScope.launch {
                    delay(ANSWER_SWITCH_CLEANUP_DELAY_MILLIS)
                    // 先切为 0ms 静默转场并等待一帧，确保 NavDisplay 对齐栈顶时不走水平视差。
                    val silentSpec = spec.copy(silentCleanup = true)
                    if (specs[previous]?.transactionId == transactionId) specs[previous] = silentSpec
                    if (specs[replacement]?.transactionId == transactionId) specs[replacement] = silentSpec
                    withFrameNanos { }
                    if (state.pendingReplacedIds.remove(previous)) {
                        host.removeReplacedEntry(previous)
                    }
                    withFrameNanos { }
                    withFrameNanos { }
                    if (specs[previous]?.transactionId == transactionId) {
                        specs.remove(previous)
                        state.activeSpecIds.remove(previous)
                    }
                    if (specs[replacement]?.transactionId == transactionId) {
                        specs.remove(replacement)
                        state.activeSpecIds.remove(replacement)
                    }
                    state.cleanupJob = null
                }
                onReplaced(previous, replacement)
            } else if (specs[previous]?.transactionId == transactionId) {
                specs.remove(previous)
                state.activeSpecIds.remove(previous)
            }
        }
    }
}

/**
 * 主栈与详情栏之间的路由：决定一个目的地进主栈还是进详情栏，以及打开前要不要先退栈。
 * [layout] 提供创建时的窗口约束，选栏时从当前两栈读取页面和归属。
 */
internal class ZhihuMainRouter(
    private val navHost: AppNavHost,
    private val detailHost: AppNavHost,
    private val paneState: ZhihuMainPaneState,
    private val layout: ZhihuMainPaneLayout,
    private val navigationCoordinator: ZhihuMainNavigationCoordinator,
    private val answerSwitchState: AnswerSwitchTransitionState,
) {
    /** 打开到详情栈，并记下此刻的主栈顶；两栈按这份记录还原打开顺序。 */
    fun openListDetail(destination: NavDestination) {
        val owner = navHost.topEntryId
        val previousDetailTop = detailHost.topEntryId
        navigationCoordinator.navigate(destination, targetHost = detailHost)
        if (detailHost.topEntryId != previousDetailTop) paneState.detailOwnerEntryId = owner
    }

    /** 主栈返回前先清理待移除的旧回答条目，保证返回目标稳定。 */
    fun backFromMainPane(): Boolean {
        answerSwitchState.flushPendingReplaced(navHost)
        return navHost.back()
    }

    /** 详情栈返回前先清理待移除的旧回答条目，保证返回目标稳定。 */
    fun backFromDetailPane(): Boolean {
        answerSwitchState.flushPendingReplaced(detailHost)
        return detailHost.back()
    }

    private fun isAnswerEntry(host: AppNavHost): Boolean {
        val top = host.top
        return top is Article && top.type == ArticleType.Answer
    }

    /** 主栈回答间切换专用入口：仅在源与目标均为 Answer 时启用方向性连续转场。 */
    fun switchAnswerFromMainPane(
        destination: NavDestination,
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
    ) {
        val previous = navHost.topEntryId
        if (isAnswerEntry(navHost) && destination is Article && destination.type == ArticleType.Answer && previous != null) {
            answerSwitchState.performSwitch(
                host = navHost,
                previous = previous,
                direction = direction,
                axis = axis,
                openReplacement = { navigationCoordinator.navigate(destination, targetHost = navHost) },
                onReplaced = { oldId, newId -> paneState.replaceDetailOwner(oldId, newId) },
            )
            return
        }
        replaceFromMainPane(destination)
    }

    /** 详情栈回答间切换专用入口：仅在源与目标均为 Answer 时启用方向性连续转场。 */
    fun switchAnswerFromDetailPane(
        destination: NavDestination,
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
    ) {
        val previous = detailHost.topEntryId
        if (isAnswerEntry(detailHost) && destination is Article && destination.type == ArticleType.Answer && previous != null) {
            answerSwitchState.performSwitch(
                host = detailHost,
                previous = previous,
                direction = direction,
                axis = axis,
                openReplacement = { openListDetail(destination) },
            )
            return
        }
        replaceFromDetailPane(destination)
    }

    fun replaceFromMainPane(destination: NavDestination) {
        answerSwitchState.flushPendingReplaced(navHost)
        val previous = navHost.topEntryId
        navHost.back()
        navigationCoordinator.navigate(destination, targetHost = navHost)
        val replacement = navHost.topEntryId
        if (previous != null && replacement != null && previous != replacement) {
            paneState.replaceDetailOwner(previous, replacement)
        }
    }

    fun replaceFromDetailPane(destination: NavDestination) {
        answerSwitchState.flushPendingReplaced(detailHost)
        detailHost.back()
        openListDetail(destination)
    }

    /** 朗读队列切换到另一篇内容时打开它；[onlyIfReading] 为 true 时，当前不在阅读页就不跳转。 */
    fun openReadingDestination(destination: NavDestination, onlyIfReading: Boolean = false) {
        val panes = currentLayout()
        val current = if (panes.hasOpenDetail) panes.selectedContentDestination else panes.stacks.currentDestination.readingDestinationOrNull()
        if (onlyIfReading && current == null) return
        if (current == destination) {
            // 手动点当前朗读项时揭开窄屏的问题覆盖页。自动跟读和分栏不改变问题栈。
            if (!onlyIfReading && panes.hasMainReadingListContext && !panes.isLargeLandscape) backFromDetailPane()
            return
        }
        if (destination is Question && current?.isDetailPaneDestination() == true) {
            if (panes.hasOpenDetail) navigateFromDetailPane(destination) else navigateFromMainPane(destination)
            return
        }
        if (panes.hasMainReadingListContext && destination.isDetailPaneDestination()) {
            navigateFromDetailPane(destination)
        } else if (panes.hasOpenDetail) {
            // 队列切换只替换当前阅读，不清掉下方的问题、设置或收藏夹。
            replaceFromDetailPane(destination)
        } else if (current != null) {
            replaceFromMainPane(destination)
        } else {
            navigateFromMainPane(destination)
        }
    }

    /** 返回和打开可能在同一回调内执行，路由判定须读取当前栈。 */
    private fun currentLayout(): ZhihuMainPaneLayout =
        layout.copy(stacks = readZhihuMainStackFacts(navHost, detailHost, paneState))

    /** 主栈里的页面发起的导航。 */
    fun navigateFromMainPane(destination: NavDestination) {
        val current = currentLayout()
        val opensInDetailHost = (destination is Question && current.stacks.currentDestination?.isDetailPaneDestination() == true) ||
            (current.useSecondaryContentNavigation && destination.opensInDetailPane())
        if (opensInDetailHost) {
            answerSwitchState.flushPendingReplaced(detailHost)
            openListDetail(destination)
        } else {
            answerSwitchState.flushPendingReplaced(navHost)
            navigationCoordinator.navigate(destination, targetHost = navHost)
        }
    }

    /** 详情栏里的页面发起的导航。 */
    fun navigateFromDetailPane(destination: NavDestination) {
        val current = currentLayout()
        when {
            !current.isLargeLandscape || current.showDetailStackListDetail -> {
                answerSwitchState.flushPendingReplaced(detailHost)
                openListDetail(destination)
            }

            current.hasMainReadingListContext && destination.isDetailPaneDestination() -> {
                answerSwitchState.flushPendingReplaced(navHost)
                navigationCoordinator.navigate(destination, targetHost = navHost)
            }

            destination is Question && current.hasMainReadingListContext -> {
                answerSwitchState.flushPendingReplaced(detailHost)
                openListDetail(destination)
            }

            destination is Video && current.hasMainReadingListContext -> {
                answerSwitchState.flushPendingReplaced(navHost)
                navigationCoordinator.navigate(destination, targetHost = navHost)
            }

            destination is Video || destination.opensInDetailPane() -> {
                answerSwitchState.flushPendingReplaced(detailHost)
                openListDetail(destination)
            }

            else -> {
                answerSwitchState.flushPendingReplaced(navHost)
                navigationCoordinator.navigate(destination, targetHost = navHost)
            }
        }
    }
}

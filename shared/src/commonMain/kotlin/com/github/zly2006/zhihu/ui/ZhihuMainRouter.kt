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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.github.zly2006.zhihu.navigation.AnswerSwitchAxis
import com.github.zly2006.zhihu.navigation.AnswerSwitchDirection
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.readingDestinationOrNull
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.ui.navigation.AppNavHost

/** 仅保存退场画面与目标 ID，不让旧回答重新参与返回或进程恢复。 */
internal class AnswerSwitchSpec(
    val targetId: String,
    val direction: AnswerSwitchDirection,
    val axis: AnswerSwitchAxis,
    val outgoing: GraphicsLayer?,
)

internal class AnswerSwitchTransitionState {
    private var recordedId: String? = null
    private var recordedLayer: GraphicsLayer? = null
    var transition by mutableStateOf<AnswerSwitchSpec?>(null)
        private set

    fun recorded(id: String, layer: GraphicsLayer) {
        recordedId = id
        recordedLayer = layer
    }

    fun forget(layer: GraphicsLayer) {
        if (recordedLayer === layer) {
            recordedLayer = null
            recordedId = null
        }
        if (transition?.outgoing === layer) clear()
    }

    fun clear() {
        transition = null
    }

    fun performSwitch(
        host: AppNavHost,
        previous: String,
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
        replace: () -> Unit,
    ) {
        val index = host.pageEntries.indexOfFirst { it.id == previous }
        if (index < 0) return
        val outgoing = recordedLayer.takeIf { recordedId == previous }
        replace()
        val replacement = host.pageEntries.elementAtOrNull(index)?.id ?: return
        if (replacement != previous) transition = AnswerSwitchSpec(replacement, direction, axis, outgoing)
    }
}

/** 单栈路由；每次动作重新读取历史，窗口约束来自当前组合。 */
internal class ZhihuMainRouter(
    private val navHost: AppNavHost,
    private val isLargeLandscape: Boolean,
    private val navigationCoordinator: ZhihuMainNavigationCoordinator,
    private val answerSwitchState: AnswerSwitchTransitionState,
) {
    private fun projection() = projectZhihuPanes(navHost.pageEntries.toList(), isLargeLandscape)

    private fun isValidSource(sourceEntryId: String?): Boolean =
        sourceEntryId == null || projection().activeEntries.any { it.id == sourceEntryId }

    fun navigate(destination: NavDestination, sourceEntryId: String? = null) {
        if (!isValidSource(sourceEntryId)) return
        answerSwitchState.clear()
        navigationCoordinator.navigate(destination, targetHost = navHost, sourceEntryId = sourceEntryId)
    }

    fun back(): Boolean {
        answerSwitchState.clear()
        return navHost.back()
    }

    fun backFrom(entryId: String) {
        val panes = projection()
        if (panes.activeEntries.none { it.id == entryId }) return
        answerSwitchState.clear()
        if (entryId == panes.right?.id && entryId != navHost.topEntryId) {
            navHost.closeDetail(entryId)
            return
        }
        while (navHost.topEntryId != entryId && navHost.back()) { }
        if (navHost.topEntryId == entryId) navHost.back()
    }

    fun replace(destination: NavDestination, sourceEntryId: String? = null) {
        if (!isValidSource(sourceEntryId)) return
        val targetId = sourceEntryId ?: navHost.topEntryId ?: return
        answerSwitchState.clear()
        navigationCoordinator.navigate(
            destination,
            targetHost = navHost,
            sourceEntryId = sourceEntryId,
            replaceEntryId = targetId,
        )
    }

    fun switchAnswer(
        destination: NavDestination,
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
        sourceEntryId: String? = null,
    ) {
        val panes = projection()
        val previous = if (sourceEntryId != null) {
            panes.activeEntries.firstOrNull { it.id == sourceEntryId }
        } else {
            panes.right ?: panes.full ?: panes.left
        } ?: return
        val previousDestination = previous.destination
        if (previousDestination !is Article || previousDestination.type != ArticleType.Answer ||
            destination !is Article || destination.type != ArticleType.Answer
        ) {
            replace(destination, previous.id)
            return
        }
        answerSwitchState.clear()
        answerSwitchState.performSwitch(navHost, previous.id, direction, axis) {
            navigationCoordinator.navigate(
                destination,
                targetHost = navHost,
                sourceEntryId = previous.id,
                replaceEntryId = previous.id,
            )
        }
    }

    /** 自动跟随只替换仍可见的上一项；手动跳转可以揭开被问题覆盖的页面。 */
    fun openReadingDestination(
        destination: NavDestination,
        previousPlayingItem: ReadingQueueItem? = null,
        fromQueue: Boolean = false,
    ) {
        val entries = navHost.pageEntries.toList()
        val panes = projectZhihuPanes(entries, isLargeLandscape)
        val previous = if (previousPlayingItem != null) {
            panes.activeEntries.lastOrNull { it.destination.matchesReadingItem(previousPlayingItem) } ?: return
        } else {
            null
        }
        if (panes.activeEntries.any { it.destination == destination }) return
        // 问题覆盖了目标时，揭开原访问，保留它的状态与身份。
        if (entries.lastOrNull()?.destination is Question &&
            (previous == null || previous.id == entries.last().id) &&
            entries.getOrNull(entries.lastIndex - 1)?.destination == destination
        ) {
            answerSwitchState.clear()
            navHost.back()
            return
        }
        // 队列点选沿用切换阅读的返回历史；标题跳转保留用户正在浏览的页面。
        val source = previous ?: (panes.right ?: panes.full ?: panes.left)?.takeIf {
            fromQueue && it.destination.readingDestinationOrNull() != null &&
                !(it.destination is Question && destination.isDetailPaneDestination())
        }
        answerSwitchState.clear()
        val replacement = source?.takeUnless { destination is Question && it.destination.isDetailPaneDestination() }
        if (fromQueue && replacement != null && replacement.id != navHost.topEntryId) {
            // 右栏旧阅读在问题下方。新选择成为最近访问，返回时保留问题，不复现旧阅读。
            Snapshot.withMutableSnapshot {
                navigationCoordinator.navigate(destination, targetHost = navHost, sourceEntryId = replacement.id)
                navHost.closeDetail(replacement.id)
            }
        } else {
            navigationCoordinator.navigate(
                destination,
                targetHost = navHost,
                sourceEntryId = source?.id,
                replaceEntryId = replacement?.id,
            )
        }
    }
}

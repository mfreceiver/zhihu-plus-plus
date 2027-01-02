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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.github.zly2006.zhihu.navigation.AnswerNavigator
import com.github.zly2006.zhihu.navigation.AnswerSwitchAxis
import com.github.zly2006.zhihu.navigation.AnswerSwitchDirection
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.Navigator
import com.github.zly2006.zhihu.navigation.withReadingQueueSource
import com.github.zly2006.zhihu.ui.navigation.AppNavHost
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.ArticleAnswerSwitchData
import com.github.zly2006.zhihu.viewmodel.ArticleLoadEnvironment
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel.CachedAnswerContent
import com.github.zly2006.zhihu.viewmodel.ZhihuApiEnvironment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Stable
internal class ArticleAnswerNavigationState(
    private val switchState: ArticleAnswerSwitchData?,
    private val environment: ZhihuApiEnvironment,
    private val viewModel: ArticleViewModel,
    private val navigator: Navigator,
    private val navHost: AppNavHost?,
    private val entryId: String?,
    private val isActiveEntry: () -> Boolean,
    private val coroutineScope: CoroutineScope,
    private val article: Article,
) {
    private val accountClient = environment.accountClient

    /** 相邻回答切换进行中。前一篇与后一篇共用一个名额，加载目标期间不接受重复或反向触发。 */
    var isSwitchingAnswer by mutableStateOf(false)
        private set

    /** 切换最终没有换页时需要复位的手势容器；被拒绝的触发挂在在途的那一次上，由它统一复位。 */
    private var pendingAborts: MutableList<() -> Unit>? = null

    val answerNavigator: AnswerNavigator?
        get() = switchState?.navigator

    /**
     * 让切换目标页直接用预取正文呈现。
     *
     * 缓存正文只负责呈现；详情请求原本附带的历史记录、相邻预取、赞同者与收藏夹状态在这里一并补齐，
     * 返回 true 表示已发起收藏夹等辅助加载，调用方无需重复发起。
     */
    fun prepareArticle(environment: ArticleLoadEnvironment): Boolean {
        val state = switchState ?: return false
        if (!isCurrentVisit()) return false
        if (!state.navigatingFromAnswerSwitch) {
            state.reset()
        }
        state.navigatingFromAnswerSwitch = false

        val pending = state.pendingInitialContent ?: return false
        state.pendingInitialContent = null
        if (pending.article != article || viewModel.hasLoaded) return false
        viewModel.seedFromCached(pending)
        val answerNavigator = state.navigator
        if (answerNavigator != null) {
            answerNavigator.pushAnswer(viewModel.toCachedContent(sourceLabel = answerNavigator.sourceName))
            viewModel.markAnswerNavigationAttached()
        }
        coroutineScope.launch {
            viewModel.recordCachedVisit(environment)
            // 记录期间其他页面可能接管切换导航，只给仍是当前来源的导航器预取。
            if (answerNavigator != null && answerNavigator === switchState.navigator) {
                if (answerNavigator.currentAnswerIndex >= answerNavigator.answerHistory.size - 1) {
                    answerNavigator.prefetchNext(article.id)
                }
                answerNavigator.prefetchPrevious()
            }
        }
        viewModel.loadCollections(environment)
        viewModel.loadAnswerRelationshipEndorsement(environment)
        viewModel.loadMoreVoters(environment, reset = true)
        return true
    }

    fun navigateToPrevious(
        axis: AnswerSwitchAxis = AnswerSwitchAxis.Vertical,
        onAborted: () -> Unit = {},
    ) {
        switchAnswer(AnswerSwitchDirection.Previous, axis, onAborted)
    }

    fun navigateToNext(
        axis: AnswerSwitchAxis = AnswerSwitchAxis.Vertical,
        onAborted: () -> Unit = {},
    ) {
        switchAnswer(AnswerSwitchDirection.Next, axis, onAborted)
    }

    /**
     * 切到相邻回答。目标在历史中时同步换页；否则先加载目标，取得目标前不改历史位置。
     * 加载失败、没有更多回答或换页未被接受时回调 [onAborted]，让手势容器把保留的偏移复位。
     */
    private fun switchAnswer(direction: AnswerSwitchDirection, axis: AnswerSwitchAxis, onAborted: () -> Unit) {
        if (!beginSwitch(onAborted)) return
        val answerNavigator = answerNavigator
        if (answerNavigator == null || !isCurrentVisit()) {
            endSwitch()
            return
        }

        val inHistory = if (direction == AnswerSwitchDirection.Previous) {
            answerNavigator.historyPreviousAnswer
        } else {
            answerNavigator.historyNextAnswer
        }
        if (inHistory != null) {
            // 先确认宿主接受换页，再写回当前内容并移动历史游标；仅在本次导航发起后且已离栈才兜底提交。
            var switched = false
            var attemptIssued = false
            try {
                switched = switchTo(
                    direction,
                    axis,
                    answerNavigator,
                    inHistory.article,
                    inHistory,
                    onAttempt = { attemptIssued = true },
                )
            } finally {
                if (attemptIssued && hasNavigatedAway()) switched = true
                if (switched) {
                    answerNavigator.pushAnswer(currentContent(answerNavigator))
                    if (direction == AnswerSwitchDirection.Previous) {
                        answerNavigator.goToPrevious()
                    } else {
                        answerNavigator.goToNext()
                    }
                }
                endSwitch(switched)
            }
            return
        }

        coroutineScope.launch {
            var switched = false
            var attemptIssued = false
            try {
                // 候选校验、同步换页与队列/历史提交放在同一次持锁内，消除目标页抢跑截断历史或队首插队窗口。
                switched = if (direction == AnswerSwitchDirection.Previous) {
                    answerNavigator.loadAndSwitchPrevious(
                        beforeCommit = { answerNavigator.pushAnswer(currentContent(answerNavigator)) },
                        trySwitch = { cached ->
                            switchTo(
                                direction,
                                axis,
                                answerNavigator,
                                cached.article,
                                cached,
                                onAttempt = { attemptIssued = true },
                            )
                        },
                        didSwitch = { attemptIssued && hasNavigatedAway() },
                    )
                } else {
                    answerNavigator.loadAndSwitchNext(
                        beforeCommit = { answerNavigator.pushAnswer(currentContent(answerNavigator)) },
                        trySwitch = { target ->
                            switchTo(
                                direction,
                                axis,
                                answerNavigator,
                                target.article,
                                target.cached,
                                onAttempt = { attemptIssued = true },
                            )
                        },
                        didSwitch = { attemptIssued && hasNavigatedAway() },
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (isCurrentVisit()) environment.handleFetchFailure("ArticleAnswerNavigation", error)
            } finally {
                endSwitch(switched || (attemptIssued && hasNavigatedAway()))
            }
        }
    }

    private fun currentContent(answerNavigator: AnswerNavigator): CachedAnswerContent =
        viewModel.toCachedContent(sourceLabel = answerNavigator.sourceName)

    /** 取得切换名额；已有切换在途时不新建，把复位回调挂到那一次上。 */
    private fun beginSwitch(onAborted: () -> Unit): Boolean {
        if (isSwitchingAnswer) {
            pendingAborts?.add(onAborted)
            return false
        }
        isSwitchingAnswer = true
        pendingAborts = mutableListOf(onAborted)
        return true
    }

    /** 释放切换名额；没有换页时通知所有等待结果的触发复位手势容器。 */
    private fun endSwitch(switched: Boolean = false) {
        val aborts = pendingAborts
        pendingAborts = null
        isSwitchingAnswer = false
        if (!switched) aborts?.distinct()?.forEach { it() }
    }

    private fun hasNavigatedAway(): Boolean =
        navHost != null && entryId != null && !navHost.containsEntry(entryId)

    private fun isCurrentVisit(): Boolean = accountClient.isCurrent &&
        environment.accountClient === accountClient &&
        coroutineScope.isActive &&
        (navHost == null || entryId == null || (isActiveEntry() && navHost.containsEntry(entryId)))

    /**
     * 发出切页。返回 false 表示导航没有替换本次访问。
     *
     * 用 [Navigator.onSwitchAnswer] 携带方向与轴向，由宿主播放回答间转场。
     */
    private fun switchTo(
        direction: AnswerSwitchDirection,
        axis: AnswerSwitchAxis,
        source: AnswerNavigator,
        target: Article,
        cached: CachedAnswerContent?,
        onAttempt: () -> Unit = {},
    ): Boolean {
        val state = switchState ?: return false
        if (!isCurrentVisit() || state.navigator !== source) return false
        val seededContent = cached?.takeIf { it.article == target }
        state.navigatingFromAnswerSwitch = true
        state.pendingInitialContent = seededContent
        val destination = target.withReadingQueueSource(article.readingQueueSourceId)
        var switched = false
        try {
            onAttempt()
            navigator.onSwitchAnswer(destination, direction, axis)
            // 导航同步替换访问；原访问仍存在说明宿主没有换页。
            switched = navHost == null || entryId == null || !navHost.containsEntry(entryId)
        } finally {
            if (hasNavigatedAway()) switched = true
            if (!switched && state.pendingInitialContent === seededContent) {
                state.pendingInitialContent = null
                state.navigatingFromAnswerSwitch = false
            }
        }
        return switched
    }
}

@Composable
internal fun rememberArticleAnswerNavigationState(
    switchState: ArticleAnswerSwitchData?,
    environment: ZhihuApiEnvironment,
    viewModel: ArticleViewModel,
    navigator: Navigator,
    navHost: AppNavHost?,
    entryId: String?,
    isActiveEntry: Boolean,
    article: Article,
): ArticleAnswerNavigationState {
    val coroutineScope = rememberAccountCoroutineScope()
    val latestIsActiveEntry = rememberUpdatedState(isActiveEntry)
    return remember(switchState, environment, viewModel, navigator, navHost, entryId, coroutineScope, article.readingQueueSourceId) {
        ArticleAnswerNavigationState(
            switchState = switchState,
            environment = environment,
            viewModel = viewModel,
            navigator = navigator,
            navHost = navHost,
            entryId = entryId,
            isActiveEntry = { latestIsActiveEntry.value },
            coroutineScope = coroutineScope,
            article = article,
        )
    }
}

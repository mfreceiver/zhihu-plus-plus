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

import com.github.zly2006.zhihu.filter.ContentOpenEventSupport
import com.github.zly2006.zhihu.i18n.AppStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.CommentHolder
import com.github.zly2006.zhihu.navigation.Home
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Question
import com.github.zly2006.zhihu.navigation.Video
import com.github.zly2006.zhihu.navigation.isSecondaryDetailDestination
import com.github.zly2006.zhihu.ui.navigation.AppNavContext
import com.github.zly2006.zhihu.ui.navigation.AppNavHost

/** 主壳导航协调：评论交接、内容打开来源、视频入口、回到主页签。平台差异由构造参数注入。 */
class ZhihuMainNavigationCoordinator(
    private val mainHost: () -> AppNavHost,
    private val tabs: () -> ZhihuMainTabsState,
    private val showMessage: (String) -> Unit,
    private val openVideo: (video: Video, contentId: String, contentType: String) -> Unit,
    private val onRouteAccepted: (NavDestination) -> Unit = {},
    private val openMainTabs: (AppNavHost) -> Unit = { it.popToRoot() },
) {
    fun navigate(
        route: NavDestination,
        targetHost: AppNavHost,
        popup: Boolean = false,
        sourceEntryId: String? = null,
        replaceEntryId: String? = null,
    ) {
        val source = if (sourceEntryId != null) {
            targetHost.pageEntries.firstOrNull { it.id == sourceEntryId } ?: return
        } else {
            targetHost.pageEntries.lastOrNull()
        }
        val replacement = if (replaceEntryId != null) {
            targetHost.pageEntries.firstOrNull { it.id == replaceEntryId } ?: return
        } else {
            null
        }
        val destination = (route as? CommentHolder)?.article ?: route
        val sourceDestination = source?.destination
        val openFrom = (if (sourceDestination == MainTabs) tabs().currentDestination.openFrom else null)
            ?: ContentOpenEventSupport.inferOpenFrom(sourceDestination, destination)
        onRouteAccepted(destination)
        if (destination is Video) {
            val (contentId, contentType) = when (sourceDestination) {
                is Article -> {
                    sourceDestination.id.toString() to when (sourceDestination.type) {
                        ArticleType.Answer -> "answer"
                        ArticleType.Article -> "article"
                    }
                }

                is Question -> {
                    sourceDestination.questionId.toString() to "question"
                }

                else -> {
                    showMessage(AppStrings.videoUnknownType)
                    return
                }
            }
            openVideo(destination, contentId, contentType)
            return
        }
        if (destination == MainTabs) {
            tabs().requestTab(Home)
            openMainTabs(mainHost())
            return
        }
        val blockedHistoryAsDetail = if (destination == Account.RecommendSettings.BlockedFeedHistory) {
            source != null && source.destination.isSecondaryDetailDestination() &&
                !source.isListPaneVisit()
        } else {
            null
        }
        val context = AppNavContext(
            openFrom = openFrom,
            pendingCommentId = (route as? CommentHolder)?.commentId,
            blockedHistoryAsDetail = blockedHistoryAsDetail,
        )
        if (replacement != null) {
            targetHost.replace(replacement, destination, context)
        } else {
            if (popup && targetHost.contains(MainTabs)) targetHost.popToRoot()
            targetHost.open(destination, context)
        }
    }
}

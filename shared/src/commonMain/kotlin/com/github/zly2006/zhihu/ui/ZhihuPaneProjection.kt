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

import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.isDetailPaneDestination
import com.github.zly2006.zhihu.navigation.isListPaneDestination
import com.github.zly2006.zhihu.navigation.isSecondaryDetailDestination
import com.github.zly2006.zhihu.ui.navigation.AppNavEntry

internal data class ZhihuPaneProjection(
    val left: AppNavEntry?,
    val right: AppNavEntry?,
    val full: AppNavEntry?,
) {
    val activeEntries: List<AppNavEntry> get() = listOfNotNull(left, right, full)
}

internal fun AppNavEntry.isListPaneVisit(): Boolean =
    destination.isListPaneDestination() &&
        (destination != Account.RecommendSettings.BlockedFeedHistory || context.blockedHistoryAsDetail != true)

/** 只投影历史，不改变访问身份或顺序。 */
internal fun projectZhihuPanes(entries: List<AppNavEntry>, isLargeLandscape: Boolean): ZhihuPaneProjection {
    require(entries.isNotEmpty()) { "entries must not be empty" }
    val top = entries.last()
    if (isLargeLandscape) {
        val destination = top.destination
        if (!top.isListPaneVisit() && (destination.isDetailPaneDestination() || destination.isSecondaryDetailDestination())) {
            var index = entries.lastIndex - 1
            while (index >= 0 && (
                    entries[index].destination.isDetailPaneDestination() ||
                        entries[index].destination.isSecondaryDetailDestination()
                ) &&
                !entries[index].isListPaneVisit()
            ) {
                index--
            }
            val source = entries.getOrNull(index)?.takeIf { it.isListPaneVisit() }
            if (source != null) return ZhihuPaneProjection(left = source, right = top, full = null)
        }
        if (top.isListPaneVisit()) {
            val previous = entries
                .getOrNull(entries.lastIndex - 1)
                ?.takeIf { it.destination.isDetailPaneDestination() }
            return ZhihuPaneProjection(left = top, right = previous, full = null)
        }
    }
    return ZhihuPaneProjection(left = null, right = null, full = top)
}

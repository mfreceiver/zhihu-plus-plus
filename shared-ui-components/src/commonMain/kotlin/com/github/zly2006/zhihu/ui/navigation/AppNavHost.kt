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

package com.github.zly2006.zhihu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.MainTabs
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.navigation.Search
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavBackStack
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import kotlin.random.Random

/** 可序列化的访问上下文；锚点消费不改变导航键的相等性。 */
@Serializable
class AppNavContext(
    val openFrom: String = "",
    var pendingCommentId: String? = null,
    private var openFromPending: Boolean = true,
    val blockedHistoryAsDetail: Boolean? = null,
) {
    fun consumeOpenFrom(): String {
        if (!openFromPending) return ""
        openFromPending = false
        return openFrom
    }

    fun consumeCommentId(): String? = pendingCommentId.also { pendingCommentId = null }
}

/** 每次访问独立持有 ViewModel 与保存状态，不复用内容的 equals。 */
@Serializable
sealed interface AppNavEntry : NavKey {
    val id: String
    val destination: NavDestination
    val context: AppNavContext

    @Serializable
    data class Page(
        override val id: String,
        override val destination: NavDestination,
        override val context: AppNavContext = AppNavContext(),
    ) : AppNavEntry

    /** 库按 key 类型选择转场，阅读与搜索须保留各自的配置。 */
    @Serializable
    data class Reading(
        override val id: String,
        override val destination: Article,
        override val context: AppNavContext = AppNavContext(),
    ) : AppNavEntry

    @Serializable
    data class Searching(
        override val id: String,
        override val destination: Search,
        override val context: AppNavContext = AppNavContext(),
    ) : AppNavEntry

    @Serializable
    data class Root(
        override val id: String,
        override val destination: NavDestination,
        override val context: AppNavContext = AppNavContext(),
    ) : AppNavEntry
}

/** 主标签页是唯一根条目；普通页面每次打开都有独立 ID。 */
class AppNavHost internal constructor(
    internal val entries: NavBackStack,
) {
    val backStack: List<NavDestination>
        get() = entries.map { (it as AppNavEntry).destination }

    val pageEntries: Sequence<AppNavEntry>
        get() = entries.asSequence().map { it as AppNavEntry }

    val top: NavDestination?
        get() = (entries.lastOrNull() as? AppNavEntry)?.destination

    val topEntryId: String?
        get() = (entries.lastOrNull() as? AppNavEntry)?.id

    fun contains(route: NavDestination): Boolean = entries.any { (it as AppNavEntry).destination == route }

    fun containsEntry(id: String): Boolean = entries.any { (it as AppNavEntry).id == id }

    fun open(route: NavDestination, context: AppNavContext = AppNavContext()) {
        if (route == MainTabs) {
            if (backStack.firstOrNull() == route) popToRoot()
            return
        }
        entries.add(newEntry(route, context))
    }

    /** 同栈分栏的来源页不一定在栈顶，替换它时保留上方详情的访问实例。 */
    fun replace(entry: AppNavEntry, route: NavDestination, context: AppNavContext = AppNavContext()): AppNavEntry? {
        val index = entries.indexOf(entry)
        if (index <= 0) return null
        return newEntry(route, context).also { entries[index] = it }
    }

    private fun newEntry(route: NavDestination, context: AppNavContext): AppNavEntry {
        require(route != MainTabs)
        val id = Random.nextLong().toString(16) + Random.nextLong().toString(16)
        return when (route) {
            is Article -> AppNavEntry.Reading(id, route, context)
            is Search -> AppNavEntry.Searching(id, route, context)
            else -> AppNavEntry.Page(id, route, context)
        }
    }

    /** 浏览器前进恢复已有访问身份，不重建同业务目标的另一条记录。 */
    fun restore(entry: AppNavEntry) {
        require(entry !is AppNavEntry.Root && entry.destination != MainTabs)
        require(entry.id.isNotBlank() && !containsEntry(entry.id))
        entries.add(entry)
    }

    fun back(): Boolean {
        if (entries.size <= 1) return false
        entries.removeAt(entries.lastIndex)
        return true
    }

    /** 关闭非栈顶的可见详情，保留后续访问。 */
    fun closeDetail(entryId: String) {
        val index = pageEntries.indexOfFirst { it.id == entryId }
        if (index > 0) entries.removeAt(index)
    }

    fun popToRoot() {
        while (entries.size > 1) entries.removeAt(entries.lastIndex)
    }

    fun onBack() {
        back()
    }
}

/** 路由序列化结构变更时更新命名空间；旧返回栈不解码，直接从当前根开始。 */
@Composable
fun rememberAppNavHost(startDestination: NavDestination): AppNavHost = key("page-instance-stack-v5") {
    val stack = rememberNavBackStack<AppNavEntry>(AppNavEntry.Root("root", startDestination))
    remember(stack) { AppNavHost(stack) }
}

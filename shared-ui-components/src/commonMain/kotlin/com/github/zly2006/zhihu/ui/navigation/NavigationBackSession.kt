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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner

/** 系统手势先同步绑定访问历史，再将原始进度交给导航库驱动转场。 */
private class NavigationBackSession(
    private val host: AppNavHost,
) : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, false, false),
    NavigationEventDispatcherOwner {
    override val navigationEventDispatcher = NavigationEventDispatcher()
    private val input = object : NavigationEventInput() {
        fun start(event: NavigationEvent) = dispatchOnBackStarted(event)

        fun progress(event: NavigationEvent) = dispatchOnBackProgressed(event)

        fun cancel() = dispatchOnBackCancelled()

        fun complete() = dispatchOnBackCompleted()
    }

    private var context: Any? = null
    private var started = false
    private var cancelled = false
    private var origin: List<AppNavEntry>? = null
    private var pending: List<AppNavEntry>? = null
    private var pendingInvalidated = false
    private var releasingPointer = false

    init {
        navigationEventDispatcher.addInput(input)
    }

    fun update(value: Any?) {
        val changed = value != context
        context = value
        if (started && (changed || origin != host.entries)) cancelPreview()
        if (pending != null && changed) pendingInvalidated = true
        isBackEnabled = host.entries.size > 1
    }

    /** 应用内侧滑不经系统分发器。先于库识别器消费失效的抬手，让它按取消回弹。 */
    val swipeGuard = Modifier.pointerInput(this) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val history = host.pageEntries.toList()
            val initialContext = context
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    if (initialContext != context || history != host.entries) change.consume()
                    // 库在 Initial 同步提交应用内侧滑。系统手势可能因反向速度回弹而没有提交回调。
                    releasingPointer = true
                    try {
                        awaitPointerEvent(PointerEventPass.Final)
                    } finally {
                        releasingPointer = false
                    }
                    break
                }
            }
        }
    }

    override fun onBackStarted(event: NavigationEvent) {
        started = true
        cancelled = false
        origin = host.pageEntries.toList()
        input.start(event)
    }

    private fun cancelPreview() {
        if (!cancelled) {
            cancelled = true
            input.cancel()
        }
    }

    override fun onBackProgressed(event: NavigationEvent) {
        if (origin != host.entries) cancelPreview()
        if (!cancelled) input.progress(event)
    }

    override fun onBackCancelled() {
        if (started) cancelPreview()
        started = false
        origin = null
    }

    override fun onBackCompleted() {
        if (started && (cancelled || origin != host.entries)) {
            onBackCancelled()
            return
        }
        pending = origin
        pendingInvalidated = false
        started = false
        origin = null
        input.complete()
    }

    /** 库会等待进度收集结束再提交，等待期间仍可能收到新的外链。 */
    fun commit(onBack: () -> Unit) {
        if (releasingPointer) return onBack()
        val expected = pending
        pending = null
        val valid = expected == null || (!pendingInvalidated && expected == host.entries)
        if (valid) onBack()
    }
}

@Composable
internal fun NavigationBackSessionHost(
    host: AppNavHost,
    context: Any?,
    onBack: () -> Unit,
    content: @Composable (swipeGuard: Modifier, commit: () -> Unit) -> Unit,
) {
    val parent = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val session = remember(host, parent) { NavigationBackSession(host) }
    DisposableEffect(session) {
        parent?.addHandler(session)
        onDispose {
            session.remove()
            session.navigationEventDispatcher.dispose()
        }
    }
    SideEffect { session.update(context) }
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides session) {
        content(session.swipeGuard) { session.commit(onBack) }
    }
}

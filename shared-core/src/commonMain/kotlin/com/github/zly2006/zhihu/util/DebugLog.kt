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

package com.github.zly2006.zhihu.util

import com.github.zly2006.zhihu.data.redactDiagnosticText
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock

const val DEBUG_LOG_VERBOSE_PREFERENCE_KEY = "debugLogVerbose"
const val DEBUG_LOG_MAX_ENTRIES = 500
private const val DEBUG_LOG_MAX_ENTRY_CHARS = 4096

data class DebugLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: AppLogLevel,
    val tag: String,
    val message: String,
    val httpStatus: Int? = null,
)

/**
 * 内存环形调试日志缓冲区，供设置页查看、复制与导出排查信息。
 * 默认始终记录脱敏后的 WARN/ERROR 与异常 HTTP 请求，避免复现时无记录可查；
 * 打开详细模式后额外记录 DEBUG/INFO 与正常 HTTP 请求。
 */
object DebugLog {
    private val lock = reentrantLock()
    private val buffer = ArrayDeque<DebugLogEntry>()
    private var nextId = 1L

    private val entriesState = MutableStateFlow<List<DebugLogEntry>>(emptyList())
    val entries: StateFlow<List<DebugLogEntry>> = entriesState.asStateFlow()

    private val verboseState = MutableStateFlow(false)
    val verboseEnabled: StateFlow<Boolean> = verboseState.asStateFlow()

    fun setVerboseEnabled(enabled: Boolean) {
        verboseState.value = enabled
    }

    fun record(
        level: AppLogLevel,
        tag: String,
        message: String,
        throwable: Throwable? = null,
        force: Boolean = false,
        httpStatus: Int? = null,
    ) {
        if (!force && !verboseState.value && level.ordinal < AppLogLevel.Warn.ordinal) return
        try {
            val raw = buildString {
                append(message)
                if (throwable != null) {
                    if (isNotEmpty()) append('\n')
                    append(throwable.stackTraceToString())
                }
            }
            val safeMessage = redactDiagnosticText(raw)
                .let { if (it.length > DEBUG_LOG_MAX_ENTRY_CHARS) it.take(DEBUG_LOG_MAX_ENTRY_CHARS) + "…(truncated)" else it }
            val timestamp = Clock.System.now().toEpochMilliseconds()
            lock.withLock {
                buffer.addLast(
                    DebugLogEntry(
                        id = nextId++,
                        timestampMillis = timestamp,
                        level = level,
                        tag = tag,
                        message = safeMessage,
                        httpStatus = httpStatus,
                    ),
                )
                while (buffer.size > DEBUG_LOG_MAX_ENTRIES) {
                    buffer.removeFirst()
                }
                entriesState.value = buffer.toList()
            }
        } catch (_: Exception) {
            // 调试日志异常不能影响业务流程。
        }
    }

    fun clear() {
        lock.withLock {
            buffer.clear()
            entriesState.value = emptyList()
        }
    }

    fun formatForExport(
        appVersion: String,
        platform: String,
        list: List<DebugLogEntry> = entriesState.value,
    ): String = buildString {
        val now = Clock.System.now().toEpochMilliseconds() / 1_000
        appendLine("Zhihu++ Debug Log")
        appendLine("Version: $appVersion")
        appendLine("Platform: $platform")
        appendLine("Verbose: ${verboseState.value}")
        appendLine("Entries: ${list.size}/$DEBUG_LOG_MAX_ENTRIES")
        appendLine("HTTP 5xx: ${list.count { it.httpStatus in 500..599 }} (502: ${list.count { it.httpStatus == 502 }})")
        appendLine("Exported: ${formatFullDateTime(now)}")
        appendLine("---")
        list.forEach { entry ->
            append('[')
            append(formatFullDateTime(entry.timestampMillis / 1_000))
            append("] ")
            append(entry.level.label.first())
            append('/')
            append(entry.tag)
            append(": ")
            appendLine(entry.message)
        }
    }.trimEnd()
}

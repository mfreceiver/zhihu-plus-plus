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

package com.github.zly2006.zhihu.runtime.environment

import com.github.zly2006.zhihu.account.ZhihuAccountClient
import com.github.zly2006.zhihu.viewmodel.ArticleAnswerSwitchData
import kotlinx.atomicfu.locks.reentrantLock
import kotlinx.atomicfu.locks.withLock

/** 同一账号客户端的来源页、详情页和后台阅读共用资源；页面只借用，不持有关闭权。 */
internal class AccountContentResources private constructor(
    private val accountClient: ZhihuAccountClient,
) {
    val answerSwitchState = ArticleAnswerSwitchData()

    private fun close() = accountClient.sessionLock.withLock {
        accountClient.sessionLock.releaseAfterUnlock { answerSwitchState.clear() }
    }

    companion object {
        private val owners = mutableMapOf<ZhihuAccountClient, AccountContentResources>()
        private val ownersLock = reentrantLock()

        /**
         * 锁顺序始终为账号锁、缓存锁；关闭回调在账号事务解锁后移除资源，不等待页面重新组合。
         */
        fun forClient(
            accountClient: ZhihuAccountClient,
        ): AccountContentResources = accountClient.sessionLock.withLock {
            check(accountClient.isCurrent) { "账号客户端已失效" }
            ownersLock.withLock {
                owners.getOrPut(accountClient) {
                    AccountContentResources(accountClient).also { resources ->
                        accountClient.invokeOnClose {
                            ownersLock.withLock { owners.remove(accountClient) }
                            resources.close()
                        }
                    }
                }
            }
        }
    }
}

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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.Article
import com.github.zly2006.zhihu.navigation.ArticleType
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.navigation.WriteAnswer
import com.github.zly2006.zhihu.reading.ReadingContentType
import com.github.zly2006.zhihu.reading.ReadingPlaybackStatus
import com.github.zly2006.zhihu.reading.ReadingQueueItem
import com.github.zly2006.zhihu.reading.ReadingStartRequest
import com.github.zly2006.zhihu.reading.hasReadableFields
import com.github.zly2006.zhihu.reading.loadReadingPlaybackSpeed
import com.github.zly2006.zhihu.reading.loadReadingPreferences
import com.github.zly2006.zhihu.reading.rememberReadingPlayerController
import com.github.zly2006.zhihu.runtime.account.rememberZhihuAccountStore
import com.github.zly2006.zhihu.runtime.environment.rememberPageEnvironment
import com.github.zly2006.zhihu.runtime.platform.rememberSettingsStore
import com.github.zly2006.zhihu.ui.articleActionText
import com.github.zly2006.zhihu.ui.components.AppAlertDialog
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppSpinner
import com.github.zly2006.zhihu.ui.components.AppTextButton
import com.github.zly2006.zhihu.ui.components.ShareAction
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.ui.platform.rememberWebViewUrlOpener
import com.github.zly2006.zhihu.ui.reportUrl
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import com.github.zly2006.zhihu.viewmodel.ArticleViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArticleActionsMenu(
    article: Article,
    viewModel: ArticleViewModel,
    answerQueueFallbackProvider: (suspend (limit: Int) -> List<Article>)? = null,
    showMenu: Boolean,
    onDismissRequest: () -> Unit,
    onRefreshRequest: () -> Unit,
    onSummaryRequest: () -> Unit,
    onAigcFlagRequest: () -> Unit,
    onExportRequest: () -> Unit,
    onSetImmersiveDoubleTap: () -> Unit = {},
) {
    val environment = rememberPageEnvironment(allowGuestAccess = true)
    val openWebUrl = rememberWebViewUrlOpener()
    val executeShareAction = rememberShareActionExecutor()
    val coroutineScope = rememberAccountCoroutineScope()
    var showReportConfirm by remember { mutableStateOf(false) }
    var actionPending by remember { mutableStateOf(false) }
    var dismissNotified by remember(showMenu) { mutableStateOf(false) }
    val sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)

    fun dismissMenu() {
        if (!dismissNotified) {
            dismissNotified = true
            onDismissRequest()
        }
    }

    fun runAction(requiresUserActivation: Boolean, action: () -> Unit) {
        if (actionPending || dismissNotified || !showMenu || !sheetState.isVisible) return
        actionPending = true
        // 原生面板退出会卸载内容；保留所有者协程，路由覆盖由 hide() 取消。
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                currentCoroutineContext().ensureActive()
                // 浏览器、分享与剪贴板必须在当前点击的用户激活内调用。
                if (requiresUserActivation) action()
                if (!sheetState.hide()) return@launch
                currentCoroutineContext().ensureActive()
                if (dismissNotified) return@launch
                dismissMenu()
                if (!requiresUserActivation) action()
            } finally {
                actionPending = false
            }
        }
    }

    @Composable
    fun MenuActionButton(
        icon: @Composable () -> Unit,
        text: String,
        enabled: Boolean = true,
        requiresUserActivation: Boolean = false,
        onClick: () -> Unit,
    ) {
        AppDropdownMenuItem(
            text = { Text(text) },
            onClick = { runAction(requiresUserActivation, onClick) },
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
            leadingIcon = icon,
            enabled = enabled && !actionPending,
        )
    }

    @Composable
    fun MenuActionButton(
        icon: ImageVector,
        text: String,
        enabled: Boolean = true,
        requiresUserActivation: Boolean = false,
        onClick: () -> Unit,
    ) {
        MenuActionButton(
            icon = { AppIcon(imageVector = icon, contentDescription = null) },
            text = text,
            enabled = enabled,
            requiresUserActivation = requiresUserActivation,
            onClick = onClick,
        )
    }

    @Composable
    fun Content() {
        val navigator = LocalNavigator.current
        val accounts by rememberZhihuAccountStore().accountsState.collectAsState()
        if (viewModel.httpClient != null) {
            MenuActionButton(
                icon = Icons.Filled.Refresh,
                text = WidgetsStrings.refresh,
                enabled = !viewModel.isLoading && !viewModel.isLoadingFullContent,
                onClick = onRefreshRequest,
            )
        }
        if (
            article.type == ArticleType.Answer &&
            viewModel.hasLoaded &&
            viewModel.questionId > 0 &&
            accounts.session.login &&
            viewModel.authorId.isNotBlank() &&
            accounts.session.profile?.id == viewModel.authorId
        ) {
            MenuActionButton(
                icon = Icons.Filled.Edit,
                text = ContentStrings.editAnswer,
                onClick = {
                    navigator.onNavigate(WriteAnswer(questionId = viewModel.questionId, questionTitle = viewModel.title))
                },
            )
        }
        MenuActionButton(
            icon = Icons.Filled.Share,
            text = ContentStrings.share,
            requiresUserActivation = true,
            onClick = {
                executeShareAction(
                    ShareAction.Share,
                    article,
                    articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                )
            },
        )

        MenuActionButton(
            icon = Icons.Filled.Summarize,
            text = ContentStrings.summarizeContent,
            onClick = onSummaryRequest,
        )

        MenuActionButton(
            icon = Icons.Filled.Flag,
            text = ContentStrings.flagAiContent,
            onClick = onAigcFlagRequest,
        )

        MenuActionButton(
            icon = Icons.Filled.ContentCopy,
            text = ContentStrings.copyLink,
            requiresUserActivation = true,
            onClick = {
                executeShareAction(
                    ShareAction.CopyLink,
                    article,
                    articleActionText(article, viewModel.questionId, viewModel.title, viewModel.authorName),
                )
            },
        )

        MenuActionButton(
            icon = Icons.Filled.FilterCenterFocus,
            text = ContentStrings.enterImmersive,
            onClick = onSetImmersiveDoubleTap,
        )

        MenuActionButton(
            icon = Icons.Filled.GetApp,
            text = ContentStrings.exportArticleFormats,
            onClick = onExportRequest,
        )
    }

    ArticleActionsMenuHost(
        showMenu = showMenu,
        onDismissRequest = ::dismissMenu,
        sheetState = sheetState,
        content = { Content() },
    )
}

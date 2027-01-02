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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.NavDestination
import com.github.zly2006.zhihu.ui.components.AppBottomSheet
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppDropdownMenuItem
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton
import com.github.zly2006.zhihu.ui.components.ShareAction
import com.github.zly2006.zhihu.ui.components.appPageActionColor
import com.github.zly2006.zhihu.ui.components.rememberAppBottomSheetState
import com.github.zly2006.zhihu.ui.components.rememberShareActionExecutor
import com.github.zly2006.zhihu.ui.state.rememberAccountCoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal sealed interface ContentExport {
    data object Image : ContentExport

    data object Markdown : ContentExport

    data class Comments(
        val initial: DataHolder.Comment? = null,
    ) : ContentExport
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContentActionsMenu(
    target: NavDestination,
    tag: String,
    shareText: () -> String,
    onDismissRequest: () -> Unit,
    onExportRequest: ((ContentExport) -> Unit)?,
    onRefreshRequest: (() -> Unit)?,
    refreshEnabled: Boolean,
    onSummaryRequest: (() -> Unit)? = null,
    onEditAnswer: (() -> Unit)? = null,
) {
    val executeShareAction = rememberShareActionExecutor()
    val coroutineScope = rememberAccountCoroutineScope()
    var actionPending by remember { mutableStateOf(false) }
    var dismissNotified by remember { mutableStateOf(false) }
    val sheetState = rememberAppBottomSheetState(skipPartiallyExpanded = true)

    fun dismissMenu() {
        if (!dismissNotified) {
            dismissNotified = true
            onDismissRequest()
        }
    }

    fun runAction(requiresUserActivation: Boolean, action: () -> Unit) {
        if (actionPending || dismissNotified || !sheetState.isVisible) return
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
        icon: ImageVector,
        text: String,
        enabled: Boolean = true,
        requiresUserActivation: Boolean = false,
        onClick: () -> Unit,
    ) {
        AppDropdownMenuItem(
            text = { Text(text) },
            onClick = { runAction(requiresUserActivation, onClick) },
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
            leadingIcon = { AppIcon(imageVector = icon, contentDescription = null) },
            enabled = enabled && !actionPending,
        )
    }

    val scrollState = rememberScrollState()
    AppBottomSheet(
        onDismissRequest = ::dismissMenu,
        modifier = Modifier.testTag(tag),
        sheetState = sheetState,
        title = ContentStrings.moreOptions,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(scrollState)
                .padding(AppDimens.Space8),
        ) {
            MenuActionButton(Icons.Filled.Share, ContentStrings.shareLink, requiresUserActivation = true) {
                executeShareAction(ShareAction.Share, target, shareText())
            }
            MenuActionButton(Icons.Filled.Link, ContentStrings.copyLink, requiresUserActivation = true) {
                executeShareAction(ShareAction.CopyLink, target, shareText())
            }
            MenuActionButton(Icons.Filled.Image, ContentStrings.shareLongImage, enabled = onExportRequest != null) {
                onExportRequest?.invoke(ContentExport.Image)
            }
            MenuActionButton(Icons.Filled.Forum, ContentStrings.exportImageWithComments, enabled = onExportRequest != null) {
                onExportRequest?.invoke(ContentExport.Comments())
            }
            MenuActionButton(Icons.Filled.ContentCopy, ContentStrings.copyMarkdown, enabled = onExportRequest != null) {
                onExportRequest?.invoke(ContentExport.Markdown)
            }
            if (onSummaryRequest != null || onRefreshRequest != null || onEditAnswer != null) {
                HorizontalDivider(Modifier.padding(vertical = AppDimens.Space8))
            }
            if (onSummaryRequest != null) {
                MenuActionButton(Icons.Filled.Summarize, ContentStrings.summarizeAction, onClick = onSummaryRequest)
            }
            if (onRefreshRequest != null) {
                MenuActionButton(Icons.Filled.Refresh, WidgetsStrings.refresh, enabled = refreshEnabled, onClick = onRefreshRequest)
            }
            if (onEditAnswer != null) {
                MenuActionButton(Icons.Filled.Edit, ContentStrings.editAnswer, onClick = onEditAnswer)
            }
        }
    }
}

@Composable
internal fun ContentTopBarActions(
    searchTag: String,
    actionsTag: String,
    onSearchClick: (() -> Unit)?,
    onMoreClick: () -> Unit,
) {
    val actionColor = appPageActionColor()
    if (onSearchClick != null) {
        AppIconButton(onClick = onSearchClick, modifier = Modifier.testTag(searchTag)) {
            AppIcon(
                Icons.Default.Search,
                contentDescription = ContentStrings.searchContent,
                modifier = Modifier.size(AppDimens.IconSizeMedium),
                tint = actionColor,
            )
        }
    }
    AppIconButton(onClick = onMoreClick, modifier = Modifier.testTag(actionsTag)) {
        AppIcon(Icons.Filled.MoreVert, contentDescription = ContentStrings.moreOptions, tint = actionColor)
    }
}

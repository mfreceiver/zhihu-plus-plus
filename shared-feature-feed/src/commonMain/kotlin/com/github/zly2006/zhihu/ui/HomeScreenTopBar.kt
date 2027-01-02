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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.SubcomposeAsyncImage
import com.github.zly2006.zhihu.i18n.FeedStrings
import com.github.zly2006.zhihu.ui.components.AppBadge
import com.github.zly2006.zhihu.ui.components.AppDimens
import com.github.zly2006.zhihu.ui.components.AppFloatingToolbar
import com.github.zly2006.zhihu.ui.components.AppIcon
import com.github.zly2006.zhihu.ui.components.AppIconButton

@Composable
private fun HomeAccountAvatarAction(
    avatarUrl: String?,
    unreadCount: Int,
    showUnreadBadge: Boolean,
    onClick: () -> Unit,
) {
    val accountLabel = FeedStrings.account
    AppIconButton(
        onClick = onClick,
        modifier = Modifier
            .size(AppDimens.TouchTarget)
            .testTag(HOME_ACCOUNT_BUTTON_TAG)
            .semantics { contentDescription = accountLabel },
    ) {
        Box(
            modifier = Modifier.size(AppDimens.AvatarSizeCompact),
            contentAlignment = Alignment.Center,
        ) {
            /** Coil 错误槽会传递头像的最小尺寸，回退图标仍保持标准尺寸。 */
            val fallbackIcon: @Composable () -> Unit = {
                AppIcon(
                    Icons.Outlined.Person,
                    contentDescription = null,
                    modifier = Modifier.wrapContentSize().size(AppDimens.IconSizeMedium),
                )
            }
            if (avatarUrl.isNullOrBlank()) {
                fallbackIcon()
            } else {
                SubcomposeAsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                    error = { fallbackIcon() },
                    contentScale = ContentScale.Crop,
                )
            }
            if (showUnreadBadge && unreadCount > 0) {
                AppBadge(modifier = Modifier.align(Alignment.TopEnd).testTag(HOME_ACCOUNT_BADGE_TAG))
            }
        }
    }
}

@Composable
internal fun HomeScreenTopBar(
    avatarUrl: String?,
    unreadCount: Int,
    showUnreadBadge: Boolean,
    onSearchClick: () -> Unit,
    onAccountClick: () -> Unit,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val searchLabel = FeedStrings.search

    AnimatedVisibility(
        visible = visible,
        modifier = modifier
            .statusBarsPadding()
            .padding(top = AppDimens.Space8, end = AppDimens.PageHorizontalPadding),
        enter = slideInVertically(tween(200)) { -it } + fadeIn(tween(150)),
        exit = slideOutVertically(tween(200)) { -it } + fadeOut(tween(150)),
    ) {
        AppFloatingToolbar(modifier = Modifier.testTag(HOME_TOP_ACTIONS_TAG)) {
            AppIconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(AppDimens.TouchTarget)
                    .testTag(HOME_SEARCH_BUTTON_TAG)
                    .semantics { contentDescription = searchLabel },
            ) {
                AppIcon(
                    Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(AppDimens.IconSizeMedium),
                )
            }
            HomeAccountAvatarAction(
                avatarUrl = avatarUrl,
                unreadCount = unreadCount,
                showUnreadBadge = showUnreadBadge,
                onClick = onAccountClick,
            )
        }
    }
}

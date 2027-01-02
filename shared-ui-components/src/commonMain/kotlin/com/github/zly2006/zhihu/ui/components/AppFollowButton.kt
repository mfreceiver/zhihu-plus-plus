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

package com.github.zly2006.zhihu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.theme.LocalAppTheme
import com.github.zly2006.zhihu.theme.readableContainerContentColor

enum class FollowButtonVariant { Header, Inline }

/** 关注操作的页面头部和行内样式。 */
@Composable
fun AppFollowButton(
    following: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: FollowButtonVariant = FollowButtonVariant.Header,
    changing: Boolean = false,
    enabled: Boolean = true,
    followLabel: String = ContentStrings.follow,
    followingLabel: String = ContentStrings.following,
    unfollowActionLabel: String = ContentStrings.unfollow,
    emphasized: Boolean = true,
) {
    val skin = LocalAppSkinTokens.current
    val actionLabel = if (following) unfollowActionLabel else followLabel
    val label = if (following) followingLabel else followLabel
    val semanticModifier = modifier.semantics {
        selected = following
        stateDescription = if (following) followingLabel else ContentStrings.notFollowing
        this.onClick(label = actionLabel, action = null)
    }
    val active = enabled && !changing
    val inline = variant == FollowButtonVariant.Inline
    val preferred = when {
        inline && following -> skin.onSurfaceVariantSummary
        inline -> skin.primary
        following || !emphasized -> skin.onSecondaryVariant
        else -> skin.onPrimary
    }
    val container = when {
        inline && following -> skin.surfaceContainerHigh
        inline -> skin.primary.copy(alpha = if (LocalAppTheme.current.isDarkTheme) 0.22f else 0.12f).compositeOver(skin.surfaceContainer)
        following || !emphasized -> skin.secondaryVariant
        else -> skin.primary
    }
    val foreground = if (inline) readableContainerContentColor(container, preferred) else preferred
    val iconSize = if (inline) 14.dp else 16.dp
    val visibleForeground = if (active) foreground else foreground.copy(alpha = foreground.alpha * 0.38f)
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.Space4)) {
            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                if (changing) {
                    AppSpinner(size = 16.dp, color = visibleForeground)
                } else {
                    AppIcon(if (following) Icons.Default.Check else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(iconSize), tint = visibleForeground)
                }
            }
            Text(label, color = visibleForeground, style = skin.footnote1)
        }
    }
    if (inline) {
        Box(
            modifier = semanticModifier
                .heightIn(min = AppDimens.TouchTarget)
                .clickable(enabled = active, role = Role.Button, onClickLabel = actionLabel, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .background(container, CircleShape)
                    .heightIn(min = 36.dp)
                    .padding(horizontal = AppDimens.Space12, vertical = AppDimens.Space4),
                contentAlignment = Alignment.Center,
            ) { content() }
        }
    } else {
        AppButton(
            onClick = onClick,
            modifier = semanticModifier.heightIn(min = AppDimens.TouchTarget),
            enabled = active,
            containerColor = container,
            contentColor = foreground,
            contentPadding = PaddingValues(horizontal = AppDimens.Space16, vertical = AppDimens.Space8),
        ) { content() }
    }
}

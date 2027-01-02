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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.zly2006.zhihu.platform.SettingsStore
import com.github.zly2006.zhihu.ui.article.ArticleBottomBarState
import com.github.zly2006.zhihu.ui.article.ArticleTopBarState
import com.github.zly2006.zhihu.ui.article.rememberArticleBottomBarState
import com.github.zly2006.zhihu.ui.article.rememberArticleTopBarState

private val barKeys = setOf("titleAutoHide", "autoHideArticleBottomBar")

internal data class ContentBars(val top: ArticleTopBarState, val bottom: ArticleBottomBarState)

@Composable
internal fun rememberContentBars(
    scrollState: ScrollState,
    settings: SettingsStore,
    searchVisible: Boolean,
    synchronizeBars: Boolean,
    showSlot: Boolean,
): ContentBars {
    val preferences by rememberObservedSettings(settings, barKeys) {
        getBoolean("titleAutoHide", false) to getBoolean("autoHideArticleBottomBar", true)
    }
    val (hideTitle, hideBottom) = preferences
    val density = LocalDensity.current
    val bottom = rememberArticleBottomBarState(
        scrollState = scrollState,
        autoHide = hideBottom,
        scrollDeltaThreshold = with(density) { 10.dp.toPx() },
        showSlot = showSlot,
        navigationBarHeightPx = WindowInsets.navigationBars.getBottom(density).toFloat(),
    )
    val top = rememberArticleTopBarState(
        scrollState = scrollState,
        autoHide = hideTitle && !searchVisible,
        followBottomBar = bottom.takeIf { synchronizeBars && hideBottom && showSlot && !searchVisible },
    )
    return remember(top, bottom) { ContentBars(top, bottom) }
}

/** 保留正文的栏位留白，完全隐藏时不放置栏内控件。 */
@Composable
private fun ScrollableContentBar(
    modifier: Modifier,
    towardTop: Boolean,
    hiddenFraction: () -> Float,
    content: @Composable () -> Unit,
) {
    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                content()
            }
        },
    ) { measurables, constraints ->
        val bar = measurables.single().measure(constraints)
        layout(bar.width, bar.height) {
            val hidden = hiddenFraction()
            if (hidden < 1f) {
                bar.placeWithLayer(0, 0) {
                    translationY = (if (towardTop) -bar.height else bar.height) * hidden
                    alpha = 1f - hidden
                }
            }
        }
    }
}

@Composable
internal fun ContentTitleBar(topBarState: ArticleTopBarState, content: @Composable () -> Unit) {
    ScrollableContentBar(
        modifier = Modifier.onSizeChanged { topBarState.heightPx = it.height.toFloat() },
        towardTop = true,
        hiddenFraction = { topBarState.hiddenFraction },
        content = content,
    )
}

@Composable
internal fun ContentBottomBar(
    bottomBarState: ArticleBottomBarState,
    readingPlayerOverlayPadding: Dp,
    content: @Composable () -> Unit,
) {
    Column {
        if (bottomBarState.showSlot) {
            ScrollableContentBar(
                modifier = Modifier.onSizeChanged { bottomBarState.heightPx = it.height.toFloat() },
                towardTop = false,
                hiddenFraction = { bottomBarState.hiddenFraction },
                content = content,
            )
        }
        Spacer(modifier = Modifier.height(readingPlayerOverlayPadding))
    }
}

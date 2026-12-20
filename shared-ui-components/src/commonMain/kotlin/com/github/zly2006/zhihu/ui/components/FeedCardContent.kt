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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.QuestionAnswer
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.data.FeedContentKind
import com.github.zly2006.zhihu.data.FeedDisplayItem
import com.github.zly2006.zhihu.data.FeedMetricKind
import com.github.zly2006.zhihu.data.authorDestination
import com.github.zly2006.zhihu.data.officialBadge
import com.github.zly2006.zhihu.data.plainSearchText
import com.github.zly2006.zhihu.data.rawAuthor
import com.github.zly2006.zhihu.data.sourceLabel
import com.github.zly2006.zhihu.i18n.ContentStrings
import com.github.zly2006.zhihu.i18n.CoreStrings
import com.github.zly2006.zhihu.i18n.ReaderStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.Account
import com.github.zly2006.zhihu.navigation.LocalNavigator
import com.github.zly2006.zhihu.theme.LocalAppSkinTokens
import com.github.zly2006.zhihu.ui.subscreens.rememberReadingTextPreferences
import com.github.zly2006.zhihu.util.formatCompactCount
import com.github.zly2006.zhihu.viewmodel.QUALITY_FILTER_MODE_PREFERENCE_KEY

/**
 * 信息流卡片右上角的更多菜单。
 *
 * 卡片只负责菜单的展开、收起和通用设置项；页面业务动作由 [menuItems] 直接提供。
 */
@Composable
internal fun FeedCardMenuBox(
    item: FeedDisplayItem,
    showMenu: Boolean,
    onShowMenuChange: (Boolean) -> Unit,
    menuItems: @Composable ColumnScope.(dismissMenu: () -> Unit) -> Unit,
) {
    val navigator = LocalNavigator.current
    AppMoreMenu(
        expanded = showMenu,
        onExpand = { onShowMenuChange(true) },
        onDismissRequest = { onShowMenuChange(false) },
        contentDescription = WidgetsStrings.moreOptions,
        menuModifier = Modifier.testTag("feed_card_more_menu"),
        compact = true,
    ) {
        menuItems { onShowMenuChange(false) }
        AppDropdownMenuItem(
            text = WidgetsStrings.appearanceSettings,
            onClick = {
                onShowMenuChange(false)
                navigator.onNavigate(Account.AppearanceSettings())
            },
        )
        if (item.isQualityFiltered) {
            AppDropdownMenuItem(
                text = WidgetsStrings.adjustQualityFilter,
                onClick = {
                    onShowMenuChange(false)
                    navigator.onNavigate(Account.RecommendSettings(QUALITY_FILTER_MODE_PREFERENCE_KEY))
                },
            )
        }
    }
}

/**
 * 信息流卡片正文内容。
 *
 * 标题在上，摘要与缩略图并排，作者信息放在底部；两套皮肤只更换字号来源，不改变信息层级。
 */
@Composable
internal fun FeedCardContent(
    item: FeedDisplayItem,
    showFeedThumbnail: Boolean,
    thumbnailModel: ImageRequest?,
    pinImages: List<DataHolder.Pin.ContentImage>,
    moreMenu: @Composable () -> Unit,
    showSourceLabel: Boolean,
    titleTrailingContent: (@Composable () -> Unit)?,
    prominentMetadata: (@Composable () -> Unit)?,
    detailsContent: (@Composable () -> Unit)?,
) {
    val (fontSizePercent, lineHeightPercent) = rememberReadingTextPreferences()
    val visiblePinImages = pinImages.takeIf { showFeedThumbnail && !item.isFiltered }.orEmpty()
    val sourceLabel = item.feed?.sourceLabel.takeUnless { item.isFiltered }
    val navigator = LocalNavigator.current
    val isMiuix = settingSkinIsMiuix()
    if (showSourceLabel) {
        FeedCardSourceLabel(sourceLabel)
    }
    if (item.isQualityFiltered) {
        Text(
            text = (item.qualityFilterReason ?: item.content).orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp).testTag("feed_quality_filter_reason"),
        )
    }
    if (prominentMetadata != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
        ) {
            Box(Modifier.weight(1f)) { prominentMetadata() }
            FeedTypeIcon(item.contentKind)
            moreMenu()
        }
    }
    val thumbnail = thumbnailModel.takeIf { showFeedThumbnail && !item.isFiltered }
    val summary = item.summary?.takeIf { it.isNotBlank() }
    if (item.title.isNotEmpty()) {
        val titleStyle = if (isMiuix) {
            LocalAppSkinTokens.current.title4.copy(fontWeight = FontWeight.SemiBold)
        } else {
            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
        }
        val scaledTitleLineHeight = if (titleStyle.lineHeight == TextUnit.Unspecified) {
            TextUnit.Unspecified
        } else {
            titleStyle.lineHeight * fontSizePercent / 100
        }
        Row(
            modifier = Modifier.padding(bottom = if (summary != null) AppDimens.FeedCardTitleSpacing else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space6),
        ) {
            Text(
                text = item.cardText(item.title, MaterialTheme.colorScheme.primary),
                style = titleStyle.copy(
                    fontSize = titleStyle.fontSize * fontSizePercent / 100,
                    lineHeight = scaledTitleLineHeight,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = (if (titleTrailingContent == null) Modifier else Modifier.weight(1f, fill = false))
                    .testTag("feed_card_title"),
            )
            titleTrailingContent?.invoke()
        }
    }
    Column {
        if (summary != null || thumbnail != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.FeedCardThumbnailSpacing)) {
                if (summary != null) {
                    Text(
                        text = item.cardText(summary, MaterialTheme.colorScheme.primary),
                        style = (if (isMiuix) LocalAppSkinTokens.current.body2 else MaterialTheme.typography.bodyMedium).copy(
                            fontSize = 14.sp * fontSizePercent / 100,
                            lineHeight = 14.sp * fontSizePercent / 100 * lineHeightPercent / 100,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (thumbnail != null) {
                    AsyncImage(
                        model = thumbnail,
                        contentDescription = WidgetsStrings.thumbnail,
                        modifier = Modifier
                            .padding(top = AppDimens.Space8)
                            .sizeIn(
                                maxHeight = AppDimens.FeedCardThumbnailMaxHeight,
                                maxWidth = AppDimens.FeedCardThumbnailMaxWidth,
                            ).clip(RoundedCornerShape(AppDimens.SmallCornerRadius)),
                        contentScale = ContentScale.FillHeight,
                    )
                }
            }
        }
        PinFeedImages(images = visiblePinImages, modifier = Modifier.padding(top = AppDimens.Space8))
        val customDetails = detailsContent.takeIf { prominentMetadata == null && !item.isFiltered }
        val details = if (prominentMetadata == null && customDetails == null) item.displayDetails else ""
        val metricCounts = item.metricCounts.takeIf { prominentMetadata == null && customDetails == null }
        val hasStats = metricCounts != null
        val hasDetails = details.isNotEmpty() || customDetails != null || hasStats
        // 类型图标只取决于内容类型，不要求卡片同时带有作者、指标或详情文本。
        val hasTypeIcon = item.contentKind != null
        val rawAuthor = item.rawAuthor
        val avatarSrc = (item.avatarSrc ?: rawAuthor?.avatarUrl)?.takeIf(String::isNotBlank)
        val authorName = (item.authorName ?: rawAuthor?.name)
            ?.let { item.feed.plainSearchText(it) }
            ?.takeUnless { it.isBlank() || it == "loading..." }
        val hasAuthorLine = avatarSrc != null || authorName != null
        if (hasDetails || hasAuthorLine || hasTypeIcon) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = AppDimens.Space8),
                verticalArrangement = Arrangement.spacedBy(AppDimens.ContentMetadataSpacing),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                ) {
                    if (hasAuthorLine) {
                        val authorDestination = item.authorDestination
                        val authorLabel = authorName
                            ?: authorDestination?.name?.takeIf(String::isNotBlank)
                            ?: ContentStrings.unknownAuthor
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = AppDimens.TouchTarget)
                                .then(
                                    if (authorDestination != null) {
                                        Modifier
                                            .semantics { contentDescription = authorLabel }
                                            .clickable(
                                                interactionSource = null,
                                                indication = contentClickFeedback(RoundedCornerShape(AppDimens.SmallCornerRadius)),
                                                onClickLabel = ReaderStrings.viewContentAuthor,
                                                role = Role.Button,
                                            ) { navigator.onNavigate(authorDestination.copy()) }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            if (avatarSrc != null) {
                                AsyncImage(
                                    model = avatarSrc,
                                    contentDescription = WidgetsStrings.avatar.takeIf { authorDestination == null && authorName == null },
                                    modifier = Modifier.clip(CircleShape).size(AppDimens.AvatarSizeSmall),
                                )
                            }
                            if (authorName != null) {
                                if (avatarSrc != null) Spacer(Modifier.width(AppDimens.Space6))
                                Text(
                                    text = authorName,
                                    style = if (isMiuix) LocalAppSkinTokens.current.footnote1 else MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            val authorBadge = item.authorBadgeV2.officialBadge()
                            if (authorBadge?.isUsefulInList == true) {
                                Spacer(Modifier.width(AppDimens.ContentMetadataSpacing))
                                AuthorBadge(authorBadge, compact = true)
                            }
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (metricCounts != null) {
                        val (primaryCount, secondaryCount, metricKind) = metricCounts
                        val (primaryIcon, primaryLabel) = when (metricKind) {
                            FeedMetricKind.Engagement -> Icons.Outlined.ThumbUp to ContentStrings.upvote
                            FeedMetricKind.Question -> Icons.Outlined.PeopleOutline to ContentStrings.follow
                        }
                        val (secondaryIcon, secondaryLabel) = when (metricKind) {
                            FeedMetricKind.Engagement -> Icons.Outlined.ChatBubbleOutline to ContentStrings.comments
                            FeedMetricKind.Question -> Icons.Outlined.QuestionAnswer to ContentStrings.answers
                        }
                        val statStyle = if (isMiuix) LocalAppSkinTokens.current.footnote2 else MaterialTheme.typography.labelSmall
                        val statColor = MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space8),
                        ) {
                            if (primaryCount >= 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    AppIcon(
                                        imageVector = primaryIcon,
                                        contentDescription = primaryLabel,
                                        tint = statColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = formatCompactCount(primaryCount),
                                        style = statStyle,
                                        color = statColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (secondaryCount >= 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    AppIcon(
                                        imageVector = secondaryIcon,
                                        contentDescription = secondaryLabel,
                                        tint = statColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = formatCompactCount(secondaryCount),
                                        style = statStyle,
                                        color = statColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    if (hasTypeIcon) {
                        FeedTypeIcon(item.contentKind)
                    }
                    if (hasDetails) {
                        moreMenu()
                    }
                }
                if (customDetails != null) {
                    customDetails()
                } else if (!hasStats && details.isNotEmpty()) {
                    Text(
                        text = item.feed.plainSearchText(details),
                        style = if (isMiuix) LocalAppSkinTokens.current.footnote2 else MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PinFeedImages(
    images: List<DataHolder.Pin.ContentImage>,
    modifier: Modifier = Modifier,
) {
    when (images.size) {
        0 -> {
            return
        }

        1 -> {
            val image = images.single()
            AsyncImage(
                model = image.feedThumbnailUrl,
                contentDescription = WidgetsStrings.pinImagePosition(1, 1),
                modifier = modifier
                    .fillMaxWidth(1f / 3f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .testTag("pin_feed_image_0"),
                contentScale = ContentScale.Crop,
            )
        }

        in 2..4 -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("pin_feed_images"),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                images.forEachIndexed { index, image ->
                    PinFeedImage(
                        image = image,
                        index = index,
                        totalCount = images.size,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                    )
                }
                repeat((3 - images.size).coerceAtLeast(0)) {
                    Spacer(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f),
                    )
                }
            }
        }

        else -> {
            val visibleImages = images.take(9)
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("pin_feed_images"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                visibleImages.chunked(3).forEachIndexed { rowIndex, rowImages ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        rowImages.forEachIndexed { columnIndex, image ->
                            val index = rowIndex * 3 + columnIndex
                            PinFeedImage(
                                image = image,
                                index = index,
                                totalCount = images.size,
                                remainingCount = (images.size - 9).takeIf { index == 8 && it > 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            )
                        }
                        repeat(3 - rowImages.size) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinFeedImage(
    image: DataHolder.Pin.ContentImage,
    index: Int,
    totalCount: Int,
    remainingCount: Int? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .testTag("pin_feed_image_$index"),
    ) {
        AsyncImage(
            model = image.feedThumbnailUrl,
            contentDescription = WidgetsStrings.pinImagePosition(index + 1, totalCount),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (remainingCount != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$remainingCount",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }
}

internal val DataHolder.Pin.ContentImage.feedThumbnailUrl: String
    get() = thumbnail.ifBlank { url }

@Composable
private fun FeedTypeIcon(kind: FeedContentKind?) {
    val (icon, label, tag) = when (kind) {
        FeedContentKind.Answer -> Triple(Icons.Outlined.QuestionAnswer, ContentStrings.answer, "feed_type_icon_answer")
        FeedContentKind.Article -> Triple(Icons.AutoMirrored.Outlined.Article, ContentStrings.article, "feed_type_icon_article")
        FeedContentKind.Pin -> Triple(Icons.Outlined.Lightbulb, ContentStrings.pin, "feed_type_icon_pin")
        FeedContentKind.Video -> Triple(Icons.Outlined.PlayCircle, ContentStrings.video, "feed_type_icon_video")
        FeedContentKind.Question -> Triple(Icons.AutoMirrored.Outlined.HelpOutline, ContentStrings.question, "feed_type_icon_question")
        FeedContentKind.Advertisement -> Triple(Icons.Outlined.Campaign, CoreStrings.adLabel, "feed_type_icon_advertisement")
        null -> return
    }
    AppIcon(
        imageVector = icon,
        contentDescription = label,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(14.dp)
            .testTag(tag),
    )
}

@Composable
private fun FeedCardSourceLabel(sourceLabel: String?) {
    val label = sourceLabel?.takeIf { it.isNotBlank() } ?: return
    val skin = LocalAppSkinTokens.current
    Text(
        text = label,
        style = skin.footnote2,
        color = skin.onSurfaceVariantSummary,
        modifier = Modifier.padding(bottom = AppDimens.FeedCardSourceLabelSpacing),
    )
}

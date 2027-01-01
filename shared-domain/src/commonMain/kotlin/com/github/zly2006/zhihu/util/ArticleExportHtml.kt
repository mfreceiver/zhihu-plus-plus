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

import com.fleeksoft.ksoup.Ksoup
import com.github.zly2006.zhihu.data.DataHolder
import com.github.zly2006.zhihu.i18n.AppLocale
import com.github.zly2006.zhihu.i18n.DomainStrings
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.ArticleType
import io.ktor.client.HttpClient
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

const val ARTICLE_EXPORT_TEMPLATE_ASSET = "article_export_template.html"
const val ARTICLE_EXPORT_IMAGE_WIDTH_KEY = "articleExportImageWidth"

/** 模板 body 单侧内边距，同时用于计算渲染视口。 */
private const val ARTICLE_EXPORT_BODY_HORIZONTAL_PADDING_CSS = 16

/** 导出图片的版心宽度，决定每行容纳的字数；字号与其余排版沿用模板。 */
enum class ArticleExportImageWidth(
    val pageWidthCss: Int,
) {
    Narrow(480),
    Standard(720),
    Wide(960),
    ;

    /** 渲染视口宽度，与模板 body 内边距合起来正好放下版心。 */
    val viewportWidthCss: Int get() = pageWidthCss + 2 * ARTICLE_EXPORT_BODY_HORIZONTAL_PADDING_CSS

    companion object {
        fun fromSetting(value: String?): ArticleExportImageWidth = entries.firstOrNull { it.name == value } ?: Standard
    }
}

/** 摘录分享图的原文来源信息，链接同时用于页脚展示与二维码编码。 */
data class ArticleExportSource(
    val type: ArticleType,
    val title: String,
    val authorName: String,
    val authorBio: String,
    val avatarUrl: String,
    val url: String,
)

data class ArticleExportFooterData(
    val exportEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
    val createdEpochSeconds: Long = 0L,
    val updatedEpochSeconds: Long = 0L,
    val includeAppAttribution: Boolean = false,
)

data class ArticleExportData(
    val title: String,
    val authorName: String,
    val authorBio: String,
    val authorAvatarSrc: String,
    val voteUpCount: Int,
    val commentCount: Int,
    val content: String,
    val footerData: ArticleExportFooterData = ArticleExportFooterData(),
)

data class ArticleExportComment(
    val authorName: String,
    val contentHtml: String,
    val createdTimeText: String,
    val imageSrc: String = "",
)

fun prepareArticleExportComment(
    authorName: String,
    content: String,
    createdTimeText: String,
): ArticleExportComment {
    val document = Ksoup.parseBodyFragment(content)
    val imageSrc = document
        .selectFirst("a.comment_img, a.comment_gif, a.comment_sticker")
        ?.attr("href")
        ?.takeIf { it.isNotBlank() }
        ?.let { safeArticleExportUrl(it, image = true) }
        .orEmpty()

    document.select("a.comment_img, a.comment_gif, a.comment_sticker").remove()
    document.body().select("p, div").forEach { element ->
        if (element.text().isBlank() && element.select("img").isEmpty()) {
            element.remove()
        }
    }

    return ArticleExportComment(
        authorName = authorName,
        contentHtml = prepareArticleExportContentHtml(document.body().html()).trim(),
        createdTimeText = createdTimeText,
        imageSrc = imageSrc,
    )
}

fun buildArticleExportCommentsHtml(
    comments: List<ArticleExportComment>,
    requestedCount: Int? = null,
): String {
    if (comments.isEmpty()) return ""
    val heading = requestedCount
        ?.takeIf { it > 0 }
        ?.let { DomainStrings.exportTopCommentsCount(minOf(it, comments.size)) }
        ?: DomainStrings.exportTopComments

    return buildString {
        append("<div class='comments-title'>$heading</div>")
        comments.forEach { comment ->
            val imageHtml = safeArticleExportUrl(comment.imageSrc, image = true)
                ?.let {
                    """
                    <img
                        class="comment-image"
                        src="${escapeArticleExportHtml(it)}"
                        alt="${DomainStrings.exportCommentImage}"
                    />
                    """.trimIndent()
                }.orEmpty()
            append(
                """
                <div class="comment">
                    <div class="comment-author">${escapeArticleExportHtml(comment.authorName)}</div>
                    <div class="comment-content">${prepareArticleExportContentHtml(comment.contentHtml)}</div>
                    $imageHtml
                    <div class="comment-time">${escapeArticleExportHtml(comment.createdTimeText)}</div>
                </div>
                """.trimIndent(),
            )
        }
    }
}

fun buildArticleExportData(
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    exportEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
): ArticleExportData = when (content) {
    is DataHolder.Answer -> {
        ArticleExportData(
            title = content.question.title,
            authorName = content.author.name,
            authorBio = content.author.headline,
            authorAvatarSrc = content.author.avatarUrl,
            voteUpCount = content.voteupCount,
            commentCount = content.commentCount,
            content = content.content,
            footerData = ArticleExportFooterData(
                exportEpochMillis = exportEpochMillis,
                createdEpochSeconds = content.createdTime,
                updatedEpochSeconds = content.updatedTime,
                includeAppAttribution = includeAppAttribution,
            ),
        )
    }

    is DataHolder.Article -> {
        ArticleExportData(
            title = content.title,
            authorName = content.author.name,
            authorBio = content.author.headline,
            authorAvatarSrc = content.author.avatarUrl,
            voteUpCount = content.voteupCount,
            commentCount = content.commentCount,
            content = content.content,
            footerData = ArticleExportFooterData(
                exportEpochMillis = exportEpochMillis,
                createdEpochSeconds = content.created,
                updatedEpochSeconds = content.updated,
                includeAppAttribution = includeAppAttribution,
            ),
        )
    }

    else -> {
        throw IllegalArgumentException("Unsupported export content type: ${content::class.simpleName}")
    }
}

fun buildArticleExportHtml(
    loadAssetText: (String) -> String,
    exportData: ArticleExportData,
    extraSectionsHtml: String = "",
    pageWidth: ArticleExportImageWidth = ArticleExportImageWidth.Standard,
    forImage: Boolean = false,
    sourceFooterHtml: String = "",
): String = renderArticleExportHtml(
    template = loadAssetText(ARTICLE_EXPORT_TEMPLATE_ASSET),
    exportData = exportData,
    extraSectionsHtml = extraSectionsHtml,
    pageWidth = pageWidth,
    forImage = forImage,
    sourceFooterHtml = sourceFooterHtml,
)

fun buildArticleExportHtml(
    loadAssetText: (String) -> String,
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    extraSectionsHtml: String = "",
    pageWidth: ArticleExportImageWidth = ArticleExportImageWidth.Standard,
    forImage: Boolean = false,
    sourceFooterHtml: String = "",
): String = buildArticleExportHtml(
    loadAssetText = loadAssetText,
    exportData = buildArticleExportData(
        content = content,
        includeAppAttribution = includeAppAttribution,
    ),
    extraSectionsHtml = extraSectionsHtml,
    pageWidth = pageWidth,
    forImage = forImage,
    sourceFooterHtml = sourceFooterHtml,
)

suspend fun buildOfflineArticleExportHtml(
    loadAssetText: (String) -> String,
    exportData: ArticleExportData,
    httpClient: HttpClient,
    includeImages: Boolean = true,
    extraSectionsHtml: String = "",
    useOriginalOnImageFetchFailure: Boolean = false,
): String = inlineArticleExportImagesForOfflineHtml(
    html = buildArticleExportHtml(
        loadAssetText = loadAssetText,
        exportData = exportData,
        extraSectionsHtml = extraSectionsHtml,
    ),
    httpClient = httpClient,
    includeImages = includeImages,
    useOriginalOnImageFetchFailure = useOriginalOnImageFetchFailure,
)

suspend fun buildOfflineArticleExportHtml(
    loadAssetText: (String) -> String,
    content: DataHolder.Content,
    includeAppAttribution: Boolean,
    httpClient: HttpClient,
    includeImages: Boolean = true,
    extraSectionsHtml: String = "",
    useOriginalOnImageFetchFailure: Boolean = false,
): String = buildOfflineArticleExportHtml(
    loadAssetText = loadAssetText,
    exportData = buildArticleExportData(
        content = content,
        includeAppAttribution = includeAppAttribution,
    ),
    httpClient = httpClient,
    includeImages = includeImages,
    extraSectionsHtml = extraSectionsHtml,
    useOriginalOnImageFetchFailure = useOriginalOnImageFetchFailure,
)

fun renderArticleExportHtml(
    template: String,
    exportData: ArticleExportData,
    extraSectionsHtml: String = "",
    pageWidth: ArticleExportImageWidth = ArticleExportImageWidth.Standard,
    forImage: Boolean = false,
    sourceFooterHtml: String = "",
): String {
    val bodyHtml = prepareArticleExportContentHtml(exportData.content)
    val extraHtml = prepareArticleExportContentHtml(extraSectionsHtml)
    if (template.isBlank()) {
        return bodyHtml + extraHtml
    }

    val footerPlaceholders = buildArticleExportFooterPlaceholders(exportData.footerData)
    val authorAvatarHtml = safeArticleExportUrl(exportData.authorAvatarSrc, image = true)
        ?.let {
            """
            <img
                class="author-avatar"
                src="${escapeArticleExportHtml(it)}"
                alt="${DomainStrings.exportAuthorAvatar}"
            />
            """.trimIndent()
        } ?: "<div class=\"author-avatar author-avatar-placeholder\"></div>"

    val authorBioHtml = exportData.authorBio
        .takeIf { it.isNotBlank() }
        ?.let { "<div class=\"author-bio\">${escapeArticleExportHtml(it)}</div>" }
        .orEmpty()

    val placeholders = mapOf(
        "{{languageTag}}" to AppLocale.languageTag,
        "{{pageClass}}" to if (forImage) "image-export" else "",
        "{{pageWidth}}" to pageWidth.pageWidthCss.toString(),
        "{{horizontalPadding}}" to ARTICLE_EXPORT_BODY_HORIZONTAL_PADDING_CSS.toString(),
        "{{title}}" to escapeArticleExportHtml(exportData.title),
        "{{authorAvatar}}" to authorAvatarHtml,
        "{{authorName}}" to escapeArticleExportHtml(exportData.authorName),
        "{{authorBio}}" to authorBioHtml,
        "{{voteCount}}" to exportData.voteUpCount.toString(),
        "{{commentCount}}" to exportData.commentCount.toString(),
        "{{bodyHtml}}" to bodyHtml,
        "{{extraSections}}" to extraHtml,
        "{{sourceFooter}}" to sourceFooterHtml,
        "{{exportedDate}}" to footerPlaceholders.exportedDate,
        "{{publishedDate}}" to footerPlaceholders.publishedDate,
        "{{editedDate}}" to footerPlaceholders.editedDate,
        "{{editedDateClass}}" to footerPlaceholders.editedDateClass,
    )
    // 只替换模板原有占位符，正文里的同名文本不能被再次当成模板执行。
    return Regex("\\{\\{[A-Za-z]+\\}\\}").replace(template) { match -> placeholders[match.value] ?: match.value }
}

/** 转义整段纯文本，保留换行和缩进。 */
fun formatExcerptBodyHtml(text: String): String {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
    val trailingLine = if (normalized.endsWith("\n")) "&#8203;" else ""
    return "<p class=\"excerpt-paragraph\">${escapeArticleExportHtml(normalized)}$trailingLine</p>"
}

/** 渲染已转义的摘录正文和由调用方生成的可信来源区域。 */
fun renderExcerptExportHtml(
    template: String,
    text: String,
    source: ArticleExportSource?,
    authorAvatarHtml: String,
    sourceQrSvg: String,
    pageWidth: ArticleExportImageWidth,
): String {
    val bodyHtml = formatExcerptBodyHtml(text)
    if (template.isBlank()) return bodyHtml
    val authorName = source?.authorName?.ifBlank { WidgetsStrings.anonymousAuthor }.orEmpty()
    val bio = source
        ?.let {
            it.authorBio.ifBlank {
                if (it.type == ArticleType.Answer) WidgetsStrings.answerContributor else WidgetsStrings.articleContributor
            }
        }.orEmpty()
    val footer = source
        ?.let {
            val prompt = if (it.type == ArticleType.Answer) WidgetsStrings.scanFullAnswer else WidgetsStrings.scanFullArticle
            """
            <section class="source-footer">
                <div class="source-details">
                    <div class="source-prompt">${escapeArticleExportHtml(prompt)}</div>
                    <div class="source-url">${escapeArticleExportHtml(it.url)}</div>
                    <div class="source-brand">Zhihu++</div>
                </div>
                <div class="source-qr">$sourceQrSvg</div>
            </section>
            """.trimIndent()
        }.orEmpty()
    val placeholders = mapOf(
        "{{languageTag}}" to AppLocale.languageTag,
        "{{pageClass}}" to if (source != null) "image-export excerpt-export" else "image-export excerpt-export excerpt-standalone",
        "{{pageWidth}}" to pageWidth.pageWidthCss.toString(),
        "{{horizontalPadding}}" to ARTICLE_EXPORT_BODY_HORIZONTAL_PADDING_CSS.toString(),
        "{{title}}" to escapeArticleExportHtml(source?.title.orEmpty()),
        "{{authorAvatar}}" to if (source != null) authorAvatarHtml else "",
        "{{authorName}}" to escapeArticleExportHtml(authorName),
        "{{authorBio}}" to if (source != null) "<div class=\"author-bio\">${escapeArticleExportHtml(bio)}</div>" else "",
        "{{voteCount}}" to "",
        "{{commentCount}}" to "",
        "{{bodyHtml}}" to bodyHtml,
        "{{extraSections}}" to "",
        "{{sourceFooter}}" to footer,
        "{{exportedDate}}" to "",
        "{{publishedDate}}" to "",
        "{{editedDate}}" to "",
        "{{editedDateClass}}" to "",
    )
    return Regex("\\{\\{[A-Za-z]+\\}\\}").replace(template) { match -> placeholders[match.value] ?: match.value }
}

fun escapeArticleExportHtml(text: String): String = buildString(text.length) {
    text.forEach { char ->
        when (char) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#x27;")
            else -> append(char)
        }
    }
}

private data class ArticleExportFooterPlaceholders(
    val exportedDate: String,
    val publishedDate: String,
    val editedDate: String,
    val editedDateClass: String,
)

private fun buildArticleExportFooterPlaceholders(footerData: ArticleExportFooterData): ArticleExportFooterPlaceholders {
    val publishedDate = footerData.createdEpochSeconds
        .takeIf { it > 0L }
        ?.let { DomainStrings.exportPublishedDate(formatArticleExportDate(it * 1000L)) }
        .orEmpty()
    val editedDate = footerData.updatedEpochSeconds
        .takeIf { it > 0L && it != footerData.createdEpochSeconds }
        ?.let { DomainStrings.exportEditedDate(formatArticleExportDate(it * 1000L)) }
        .orEmpty()

    return ArticleExportFooterPlaceholders(
        exportedDate = DomainStrings.exportExportedDate(formatArticleExportDate(footerData.exportEpochMillis)),
        publishedDate = publishedDate,
        editedDate = editedDate,
        editedDateClass = if (editedDate.isBlank()) "export-footer-line is-hidden" else "export-footer-line",
    )
}

fun formatArticleExportDate(epochMillis: Long): String {
    val dateTime = Instant
        .fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return buildString {
        append(dateTime.year.toString().padStart(4, '0'))
        append('-')
        append((dateTime.month.ordinal + 1).twoDigitString())
        append('-')
        append(dateTime.day.twoDigitString())
        append(' ')
        append(dateTime.hour.twoDigitString())
        append(':')
        append(dateTime.minute.twoDigitString())
    }
}

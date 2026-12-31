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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.github.zly2006.zhihu.i18n.WidgetsStrings
import com.github.zly2006.zhihu.navigation.ArticleType
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

private const val MAX_CARD_HEIGHT = 12000
private const val QR_SIZE = 196
private const val FOOTER_PADDING = 26
private val ink = 0xff202e3b.toInt()
private val accent = 0xff217672.toInt()
private val muted = 0xff7a8791.toInt()
private val rule = 0xffe4dfd4.toInt()
private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

private fun cardText(
    text: String,
    width: Int,
    size: Float,
    color: Int = ink,
    face: Typeface = Typeface.DEFAULT,
    spacing: Float = 0f,
    tracking: Float = 0f,
): StaticLayout {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = size
        typeface = face
        this.color = color
        letterSpacing = tracking
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setIncludePad(false)
        .setLineSpacing(spacing, 1f)
        .setBreakStrategy(if (face == Typeface.DEFAULT_BOLD) Layout.BREAK_STRATEGY_HIGH_QUALITY else Layout.BREAK_STRATEGY_SIMPLE)
        .build()
}

private fun Canvas.place(layout: StaticLayout, x: Int, y: Int) {
    save()
    translate(x.toFloat(), y.toFloat())
    layout.draw(this)
    restore()
}

/** 各块先按实际字形测量，确认完整内容能放入单张图后再分配像素。 */
internal fun renderExcerpt(text: String, source: ExcerptSource?, avatar: Bitmap?): Bitmap? {
    val answer = source?.type == ArticleType.Answer
    val title = source?.title?.takeIf(String::isNotBlank)?.let { cardText(it, 848, 48f, 0xff16222c.toInt(), Typeface.DEFAULT_BOLD, 16f) }
    val author = source?.authorName.orEmpty().ifBlank { WidgetsStrings.anonymousAuthor }
    val name = cardText(author, 758, 32f, ink, medium, 10f)
    val bio = source?.authorBio.orEmpty().trim().ifBlank {
        if (answer) WidgetsStrings.answerContributor else WidgetsStrings.articleContributor
    }
    val subtitle = cardText(bio, 758, 24f, muted, spacing = 6f)
    val authorTop = 160 + (title?.height?.plus(36) ?: 0)
    val authorHeight = name.height + 4 + subtitle.height
    val divider = authorTop + maxOf(68, authorHeight) + 40
    val bodyTop = if (source == null) 160 else divider + 46
    val paragraphs = mutableListOf<Pair<Int, StaticLayout>>()
    var bottom = bodyTop
    var blankLine = false
    for (line in text.lineSequence()) {
        if (line.isBlank()) {
            blankLine = true
            continue
        }
        if (paragraphs.isNotEmpty()) bottom += if (blankLine) 46 else 28
        blankLine = false
        val layout = cardText(line, 816, 42f, spacing = 22f)
        paragraphs += bottom to layout
        bottom += layout.height
        if (bottom > MAX_CARD_HEIGHT) return null
    }
    val footerTop = maxOf(bodyTop + 96, bottom) + if (source == null) 56 else 40
    val prompt = cardText(if (answer) WidgetsStrings.scanFullAnswer else WidgetsStrings.scanFullArticle, 596, 28f, accent, medium)
    val link = source?.let { cardText(it.url, 596, 25f, 0xff4e5d69.toInt(), Typeface.MONOSPACE, 10f) }
    val signature = cardText("Zhihu++", 596, 22f, muted, medium, tracking = 0.04f)
    val leftHeight = prompt.height + 8 + (link?.height ?: 0) + 12 + signature.height
    val cardBottom = if (link == null) footerTop else footerTop + 2 * FOOTER_PADDING + maxOf(QR_SIZE, leftHeight)
    if (cardBottom + 56 > MAX_CARD_HEIGHT) return null

    val bitmap = Bitmap.createBitmap(1080, cardBottom + 56, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    with(Canvas(bitmap)) {
        drawColor(0xffefece4.toInt())
        val card = RectF(48f, 56f, 1032f, cardBottom.toFloat())
        paint.color = 0xfffaf9f5.toInt()
        paint.setShadowLayer(28f, 0f, 10f, 0x14202e3b)
        drawRoundRect(card, 32f, 32f, paint)
        paint.clearShadowLayer()
        paint.color = accent
        drawRoundRect(116f, 120f, 188f, 128f, 4f, 4f, paint)
        paint.strokeWidth = 1.5f
        if (source != null && link != null) {
            title?.let { place(it, 116, 160) }
            drawAuthorAvatar(avatar, author, authorTop)
            val nameTop = authorTop + (68 - authorHeight).coerceAtLeast(0) / 2
            place(name, 206, nameTop)
            place(subtitle, 206, nameTop + name.height + 4)
            paint.color = rule
            drawLine(116f, divider.toFloat(), 964f, divider.toFloat(), paint)

            save()
            clipRect(48, footerTop, 1032, cardBottom)
            paint.color = 0xfff2efe7.toInt()
            drawRoundRect(card, 32f, 32f, paint)
            restore()
            paint.color = rule
            drawLine(48f, footerTop.toFloat(), 1032f, footerTop.toFloat(), paint)
            val promptTop = footerTop + FOOTER_PADDING + (QR_SIZE - leftHeight).coerceAtLeast(0) / 2
            place(prompt, 116, promptTop)
            place(link, 116, promptTop + prompt.height + 8)
            place(signature, 116, promptTop + leftHeight - signature.height)
            drawSourceQr(source.url, 964 - QR_SIZE, footerTop + FOOTER_PADDING + (leftHeight - QR_SIZE).coerceAtLeast(0) / 2)
        }
        paint.color = 0xcc217672.toInt()
        drawRoundRect(116f, bodyTop + 6f, 121f, bottom - 6f, 2.5f, 2.5f, paint)
        for ((y, layout) in paragraphs) place(layout, 148, y)
        paint.color = rule
        paint.style = Paint.Style.STROKE
        drawRoundRect(card, 32f, 32f, paint)
    }
    return bitmap
}

private fun Canvas.drawAuthorAvatar(avatar: Bitmap?, author: String, top: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val cy = top + 34f
    if (avatar == null) {
        paint.color = 0xffe3eceb.toInt()
        drawCircle(150f, cy, 34f, paint)
        paint.color = accent
        paint.typeface = medium
        paint.textSize = 30f
        paint.textAlign = Paint.Align.CENTER
        drawText(author, 0, author.offsetByCodePoints(0, 1), 150f, cy - (paint.ascent() + paint.descent()) / 2, paint)
    } else {
        val side = minOf(avatar.width, avatar.height)
        val x = (avatar.width - side) / 2
        val y = (avatar.height - side) / 2
        save()
        clipPath(Path().apply { addCircle(150f, cy, 34f, Path.Direction.CW) })
        drawBitmap(avatar, Rect(x, y, x + side, y + side), Rect(116, top, 184, top + 68), paint)
        restore()
    }
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.5f
    paint.color = 0xffdfd9cd.toInt()
    drawCircle(150f, cy, 34f, paint)
}

/** ZXing 默认保留四个模块的静区，输出整数倍码点，避免缩放插值。 */
private fun Canvas.drawSourceQr(url: String, left: Int, top: Int) {
    val matrix = QRCodeWriter().encode(
        url,
        BarcodeFormat.QR_CODE,
        QR_SIZE,
        QR_SIZE,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
    )
    val box = RectF(left.toFloat(), top.toFloat(), (left + QR_SIZE).toFloat(), (top + QR_SIZE).toFloat())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0xffffffff.toInt()
    drawRoundRect(box, 16f, 16f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.5f
    paint.color = 0xffdfd9cd.toInt()
    drawRoundRect(box, 16f, 16f, paint)
    paint.style = Paint.Style.FILL
    paint.isAntiAlias = false
    paint.color = 0xff1a2630.toInt()
    for (y in 0 until QR_SIZE) {
        var x = 0
        while (x < QR_SIZE) {
            if (!matrix[x, y]) {
                x++
                continue
            }
            val start = x
            while (x < QR_SIZE && matrix[x, y]) x++
            drawRect(left + start.toFloat(), top + y.toFloat(), left + x.toFloat(), top + y + 1f, paint)
        }
    }
}

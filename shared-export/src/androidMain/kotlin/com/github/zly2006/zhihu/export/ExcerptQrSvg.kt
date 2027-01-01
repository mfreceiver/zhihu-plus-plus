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

package com.github.zly2006.zhihu.export

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** 将来源链接编码为带四模块静区的可信矢量二维码。 */
internal fun buildSourceQrSvg(url: String): String {
    if (url.isEmpty()) return ""
    val matrix = QRCodeWriter().encode(
        url,
        BarcodeFormat.QR_CODE,
        0,
        0,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4),
    )
    val width = matrix.width
    val height = matrix.height
    return buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" shape-rendering=\"crispEdges\" role=\"img\" aria-label=\"QR\">")
        append("<rect width=\"$width\" height=\"$height\" fill=\"#ffffff\"/>")
        for (y in 0 until height) {
            var x = 0
            while (x < width) {
                if (!matrix[x, y]) {
                    x++
                    continue
                }
                val start = x
                while (x < width && matrix[x, y]) x++
                append("<rect x=\"$start\" y=\"$y\" width=\"${x - start}\" height=\"1\" fill=\"#1a2630\"/>")
            }
        }
        append("</svg>")
    }
}

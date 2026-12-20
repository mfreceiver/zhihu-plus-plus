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

package com.github.zly2006.zhihu.updater

import com.github.zly2006.zhihu.account.createDirectHttpClient
import com.github.zly2006.zhihu.util.raiseForStatus
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.decodeURLPart
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val ZHIHU_PLUS_PLUS_GITHUB_OWNER = "mfreceiver"
const val ZHIHU_PLUS_PLUS_GITHUB_REPO = "zhihu-plus-plus"
const val ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL =
    "https://api.github.com/repos/$ZHIHU_PLUS_PLUS_GITHUB_OWNER/$ZHIHU_PLUS_PLUS_GITHUB_REPO/releases/latest"
const val ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL =
    "https://github.com/$ZHIHU_PLUS_PLUS_GITHUB_OWNER/$ZHIHU_PLUS_PLUS_GITHUB_REPO/releases"

private const val UPDATE_CHECK_TIMEOUT_MS = 15_000L
private const val UPDATE_CHECK_USER_AGENT = "zhihu-plus-plus-lite"

private val updateCheckJson = Json { ignoreUnknownKeys = true }

@Serializable
data class GithubRelease(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String? = null,
    val body: String? = null,
)

/**
 * 更新检查结果：只比对版本号并给出经校验的发布页地址，不执行下载或安装。
 */
sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult

    data class UpdateAvailable(
        val tagName: String,
        val releaseUrl: String,
    ) : UpdateCheckResult
}

/** 创建仅用于检查更新的直连客户端；调用方负责关闭。 */
fun createUpdateCheckHttpClient(): HttpClient = createDirectHttpClient {
    install(HttpTimeout)
    install(ContentNegotiation) {
        json(updateCheckJson)
    }
}

private fun String.isReleasePathSegment(): Boolean = isNotBlank() && this != "." && this != ".." && '/' !in this && '\\' !in this

/** 仅接受本仓库官方 releases/tag/{tag} HTTPS 地址，防止跳转到异常域名或路径。 */
fun isValidReleasePageUrl(value: String): Boolean = runCatching {
    val url = Url(value)
    val segments = url.encodedPath.split('/').map { it.decodeURLPart() }
    url.protocol.name == "https" &&
        url.host == "github.com" &&
        url.port == 443 &&
        url.user == null &&
        url.password == null &&
        segments.size == 6 &&
        segments.take(5) == listOf("", ZHIHU_PLUS_PLUS_GITHUB_OWNER, ZHIHU_PLUS_PLUS_GITHUB_REPO, "releases", "tag") &&
        segments[5].isReleasePathSegment()
}.getOrDefault(false)

/** 返回校验通过的发布页地址；缺失或非法时回退到仓库 Releases 列表页。 */
fun GithubRelease.officialReleasePageUrl(): String =
    htmlUrl?.takeIf(::isValidReleasePageUrl) ?: ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL

/** 获取 GitHub 最新正式发布元数据（不包含 pre-release）。 */
suspend fun fetchLatestRelease(client: HttpClient): GithubRelease =
    client
        .get(ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL) {
            timeout { requestTimeoutMillis = UPDATE_CHECK_TIMEOUT_MS }
            headers {
                append(HttpHeaders.UserAgent, UPDATE_CHECK_USER_AGENT)
                append(HttpHeaders.Accept, "application/vnd.github+json")
            }
        }.raiseForStatus()
        .body<GithubRelease>()

/**
 * 比较当前版本与最新标签：
 * - 两者相等时视为最新；
 * - 均可按语义版本解析时按大小比较；
 * - 远端标签无法解析时保守提示有新版本并展示原始标签；
 * - 远端标签缺失属于无效响应，抛出 [IllegalArgumentException]，由调用方按检查失败处理。
 */
fun compareReleaseVersion(
    currentVersion: String,
    release: GithubRelease,
): UpdateCheckResult {
    val tag = release.tagName.trim()
    val current = currentVersion.trim()
    // 空标签若与当前版本一同判为“已是最新”，会把无效响应误报为最新，因此要求标签非空。
    require(tag.isNotEmpty()) { "release.tagName must not be blank" }
    if (tag == current) return UpdateCheckResult.UpToDate
    val currentSemver = runCatching { SemanticVersion.fromString(current) }.getOrNull()
    val latestSemver = runCatching { SemanticVersion.fromString(tag) }.getOrNull()
    return if (currentSemver != null && latestSemver != null) {
        if (latestSemver > currentSemver) {
            UpdateCheckResult.UpdateAvailable(tag, release.officialReleasePageUrl())
        } else {
            UpdateCheckResult.UpToDate
        }
    } else {
        UpdateCheckResult.UpdateAvailable(tag, release.officialReleasePageUrl())
    }
}

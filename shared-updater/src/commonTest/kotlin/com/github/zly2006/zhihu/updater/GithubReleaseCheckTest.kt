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

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GithubReleaseCheckTest {
    @Test
    fun releasePageUrlAcceptsOnlyOwnRepoTagUrls() {
        assertTrue(isValidReleasePageUrl("https://github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.10"))
        assertFalse(isValidReleasePageUrl("http://github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.10"))
        assertFalse(isValidReleasePageUrl("https://github.com/zly2006/zhihu-plus-plus/releases/tag/0.32.1-lite.10"))
        assertFalse(isValidReleasePageUrl("https://evil.example/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.10"))
        assertFalse(isValidReleasePageUrl("https://user:pass@github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.10"))
        assertFalse(isValidReleasePageUrl("https://github.com/mfreceiver/zhihu-plus-plus/releases/latest"))
        assertFalse(isValidReleasePageUrl("https://github.com/mfreceiver/zhihu-plus-plus/releases/download/0.32.1-lite.10/app.apk"))
        assertFalse(isValidReleasePageUrl("https://github.com/mfreceiver/zhihu-plus-plus/releases/tag/.."))
    }

    @Test
    fun semanticVersionOrdersLiteReleasesProperly() {
        val v9 = SemanticVersion.fromString("0.32.1-lite.9")
        val v10 = SemanticVersion.fromString("0.32.1-lite.10")
        val vNext = SemanticVersion.fromString("0.32.2")
        assertTrue(v9 < v10)
        assertTrue(v10 < vNext)
    }

    @Test
    fun compareReleaseVersionHandlesEqualNewerOlderAndUnparseableTags() {
        val validUrl = "https://github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.10"
        assertEquals(
            UpdateCheckResult.UpToDate,
            compareReleaseVersion("0.32.1-lite.10", GithubRelease(tagName = "0.32.1-lite.10", htmlUrl = validUrl)),
        )
        assertEquals(
            UpdateCheckResult.UpToDate,
            compareReleaseVersion("0.32.1-lite.10", GithubRelease(tagName = "0.32.1-lite.9", htmlUrl = validUrl)),
        )
        val available = assertIs<UpdateCheckResult.UpdateAvailable>(
            compareReleaseVersion("0.32.1-lite.9", GithubRelease(tagName = "0.32.1-lite.10", htmlUrl = validUrl)),
        )
        assertEquals("0.32.1-lite.10", available.tagName)
        assertEquals(validUrl, available.releaseUrl)

        val fallback = assertIs<UpdateCheckResult.UpdateAvailable>(
            compareReleaseVersion(
                "0.32.1-lite.9",
                GithubRelease(tagName = "custom-tag", htmlUrl = "https://evil.example/fake"),
            ),
        )
        assertEquals("custom-tag", fallback.tagName)
        assertEquals(ZHIHU_PLUS_PLUS_GITHUB_RELEASES_PAGE_URL, fallback.releaseUrl)

        // 缺少标签的响应不能被判为“已是最新”。
        assertFailsWith<IllegalArgumentException> {
            compareReleaseVersion("0.32.1-lite.10", GithubRelease(tagName = " ", htmlUrl = validUrl))
        }
    }

    @Test
    fun fetchLatestReleaseSendsExpectedHeadersAndParsesPayload() = runTest {
        var requestedUrl = ""
        var userAgent: String? = null
        var accept: String? = null
        val client = HttpClient(
            MockEngine { request ->
                requestedUrl = request.url.toString()
                userAgent = request.headers[HttpHeaders.UserAgent]
                accept = request.headers[HttpHeaders.Accept]
                respond(
                    content =
                        """
                        {
                          "tag_name": "0.32.1-lite.11",
                          "html_url": "https://github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.11",
                          "body": "notes",
                          "draft": false
                        }
                        """.trimIndent(),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            },
        ) {
            install(HttpTimeout)
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        try {
            val release = fetchLatestRelease(client)
            assertEquals(ZHIHU_PLUS_PLUS_GITHUB_LATEST_RELEASE_URL, requestedUrl)
            assertEquals("zhihu-plus-plus-lite", userAgent)
            assertEquals("application/vnd.github+json", accept)
            assertEquals("0.32.1-lite.11", release.tagName)
            assertEquals("https://github.com/mfreceiver/zhihu-plus-plus/releases/tag/0.32.1-lite.11", release.htmlUrl)
            assertEquals("notes", release.body)
        } finally {
            client.close()
        }
    }
}

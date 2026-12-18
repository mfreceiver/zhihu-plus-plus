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

package buildlogic

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet

/**
 * 共享 KMP 模块的统一约定：本仓库只构建 Android Lite，
 * 不再声明 JVM、Wasm、Apple 目标，也不接入 iOS 变体切换。
 */
@Suppress("UnstableApiUsage")
class ZhihuKmpConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val versions = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        val jvmVersion = versions.findVersion("jvm").get().requiredVersion
        val compileSdk =
            versions
                .findVersion("compileSdk")
                .get()
                .requiredVersion
                .toInt()
        val compileSdkMinor =
            versions
                .findVersion("compileSdkMinor")
                .get()
                .requiredVersion
                .toInt()

        // 变体目录固定为 androidLite；显式请求其它包型时直接报错，避免静默得到 Lite 产物。
        val requestedVariant = project.providers.gradleProperty("zhihuAndroidVariant").orNull
        require(requestedVariant == null || requestedVariant.equals("lite", ignoreCase = true)) {
            "仓库仅构建 Android Lite，不支持 zhihuAndroidVariant=$requestedVariant"
        }

        project.plugins.withId("org.jetbrains.kotlin.multiplatform") {
            project.extensions.configure(KotlinMultiplatformExtension::class.java) { kmp ->
                kmp.jvmToolchain(jvmVersion.toInt())
                kmp.compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
                project.tasks.withType(Test::class.java).configureEach { task ->
                    // 测试的默认账户和数据库不得落到真实用户目录。
                    val home = project.layout.buildDirectory
                        .dir("test-home/${task.name}")
                        .get()
                        .asFile
                    // 既有界面回归固定中文；语言切换用例显式选择目标语言。
                    task.systemProperty("user.language", "zh")
                    task.systemProperty("user.country", "CN")
                    task.systemProperty("user.home", home.absolutePath)
                    task.systemProperty("java.util.prefs.userRoot", home.resolve("prefs").absolutePath)
                    task.systemProperty("java.util.prefs.systemRoot", home.resolve("system-prefs").absolutePath)
                    task.maxParallelForks = 1
                    task.maxHeapSize = "1g"
                }
                project.plugins.withId("com.android.kotlin.multiplatform.library") {
                    kmp.targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java).configureEach { target ->
                        target.compileSdk {
                            version = release(compileSdk) { minorApiLevel = compileSdkMinor }
                        }
                        target.minSdk = 27
                        target.compilerOptions.jvmTarget.set(JvmTarget.fromTarget(jvmVersion))
                        target.withHostTest {}
                    }
                }
            }
        }
    }
}

/** Android 变体目录固定为 Lite；androidFull 不参与编译。 */
fun KotlinSourceSet.configureAndroidVariant(miuixThemeMain: KotlinSourceSet? = null) {
    kotlin.srcDir("src/androidLite/kotlin")
    if (miuixThemeMain != null) dependsOn(miuixThemeMain)
}

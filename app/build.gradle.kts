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

import com.mikepenz.aboutlibraries.plugin.AboutLibrariesTask
import kotlin.io.encoding.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.kotlin.plugin.compose)
    id("kotlin-parcelize")
    id("zhihu.formatting")
}

val signingKey = providers.environmentVariable("signingKey").orNull?.takeIf { it.isNotBlank() }

// 密钥库在任务执行时解码到构建目录，不写入源码目录；配置缓存命中时配置脚本不运行，不能在配置阶段生成文件。
val signingKeystoreFile = layout.buildDirectory.file("signing/zhihu.jks")
if (signingKey != null) {
    tasks.register("writeSigningKeystore") {
        // 任务动作只捕获局部变量：引用脚本属性会带上脚本项目，配置缓存无法保存。
        val keystoreFile = layout.buildDirectory.file("signing/zhihu.jks")
        outputs.file(keystoreFile)
        // 密钥只在执行时从环境变量读取，不进入配置缓存；每次都重写，避免换密钥后沿用旧文件。
        outputs.upToDateWhen { false }
        doLast {
            val key = System.getenv("signingKey")?.takeIf { it.isNotBlank() } ?: error("signingKey is not set")
            keystoreFile.get().asFile.apply {
                parentFile.mkdirs()
                writeBytes(Base64.decode(key))
            }
        }
    }
    tasks.matching { it.name.startsWith("validateSigning") }.configureEach { dependsOn("writeSigningKeystore") }
}

android {
    namespace = "com.github.zly2006.zhihu"
    compileSdk {
        version =
            release(
                libs.versions.compileSdk
                    .get()
                    .toInt(),
            ) {
                minorApiLevel =
                    libs.versions.compileSdkMinor
                        .get()
                        .toInt()
            }
    }
    sourceSets
        .getByName("main")
        .assets.directories
        .add(rootProject.file("shared-export/src/commonMain/resources").path)

    defaultConfig {
        applicationId = "cn.vectory.zhipp"
        minSdk = 27
        targetSdk = 35
        versionCode = property("app.versionCode").toString().toIntOrNull() ?: 1
        versionName = property("app.versionName").toString()
    }

    flavorDimensions += "version"
    productFlavors {
        create("lite") {
            dimension = "version"
            isDefault = true
        }
    }

    androidResources {
        @Suppress("UnstableApiUsage")
        localeFilters += listOf("en", "zh")
    }

    // 签名块不写入仅 Google 可解密的依赖清单；F-Droid 等第三方源要求关闭。
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        if (signingKey != null) {
            register("env") {
                storeFile = signingKeystoreFile.get().asFile
                storePassword = System.getenv("keyStorePassword")
                keyAlias = System.getenv("keyAlias")
                keyPassword = System.getenv("keyPassword")
            }
        }
    }

    buildTypes {
        val gitRevision =
            providers.exec {
                workingDir(rootProject.projectDir)
                commandLine("git", "--no-replace-objects", "rev-parse", "--short=7", "HEAD")
                setEnvironment(environment.filterKeys { !it.startsWith("GIT_") })
                isIgnoreExitValue = true
            }
        val gitHash =
            if (gitRevision.result.get().exitValue == 0) {
                gitRevision.standardOutput.asText
                    .get()
                    .trim()
            } else {
                "unknown"
            }
        debug {
            manifestPlaceholders["zhihuBuildType"] = "debug"
            manifestPlaceholders["zhihuGitHash"] = gitHash
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["zhihuBuildType"] = "release"
            manifestPlaceholders["zhihuGitHash"] = gitHash
            if (signingKey != null) {
                signingConfig = signingConfigs["env"]
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.jvm.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.jvm.get())
    }
    kotlin {
        jvmToolchain(
            libs.versions.jvm
                .get()
                .toInt(),
        )
    }
    buildFeatures {
        viewBinding = false
        compose = true
    }

    packaging {
        resources {
            merges +=
                listOf(
                    "META-INF/LICENSE-MIT.txt",
                    "META-INF/LICENSE-UPSTREAM-MIT.txt",
                    "META-INF/LICENSE-APACHE-2.0.txt",
                    "META-INF/NOTICE.md",
                )
            // Android 的导出和 WebView 从 assets 读取这两个共享文件。
            excludes +=
                listOf(
                    "/article_export_template.html",
                    "/footnotes.js",
                    "META-INF/DEPENDENCIES",
                    "META-INF/**/LICENSE",
                    "META-INF/**/LICENSE.txt",
                    "META-INF/proguard/*",
                    "**.kotlin_module",
                    "kotlin-tooling-metadata.json",
                    "DebugProbesKt.bin",
                )
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (name.contains("Debug")) compilerOptions.freeCompilerArgs.add("-Xdebug")
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":shared-core"))
    implementation(project(":shared-domain"))
    implementation(project(":shared-runtime"))
    implementation(project(":shared-design-system"))
    implementation(project(":shared-ui-components"))
    implementation(project(":shared-ui-base"))
    implementation(project(":shared-reading"))
    implementation(project(":shared-feature-settings"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.ktor.client.core.jvm)
    implementation(libs.ktor.client.android)
    implementation(libs.ktor.client.content.negotiation.jvm)
    implementation(libs.ktor.serialization.kotlinx.json)

    implementation(libs.markdown.renderer)
    // HRM 的普通正文也会读取 DiagramTheme.Default。
    runtimeOnly(libs.diagram.core)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3.android)
    implementation(libs.coil.gif)

    implementation(libs.zxing.android.embedded)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.jetbrains.lifecycle.runtime.compose)
    implementation(libs.jetbrains.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.livedata.ktx)

    implementation(libs.androidx.webkit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.jb.compose.runtime)
    implementation(libs.jb.compose.foundation)
    implementation(libs.material3)
    implementation(libs.jb.compose.ui)
    implementation(libs.jb.compose.ui.graphics)
    implementation(libs.jb.compose.animation)
    implementation(libs.jb.compose.animation.core)
    implementation(libs.jb.compose.components.resources.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.aboutlibraries.compose.m3)
    debugImplementation(libs.compose.ui.tooling)
}

/** Android 仅保留 Lite 包型，图表围栏显示为代码，可省去解析、布局和绘图库。 */
val diagramModules =
    setOf(
        "diagram-layout",
        "diagram-layout-android",
        "diagram-parser",
        "diagram-parser-android",
        "diagram-render",
        "diagram-render-android",
    )
configurations.configureEach {
    if (name.endsWith("RuntimeClasspath")) {
        diagramModules.forEach { exclude(group = "io.github.huarangmeng", module = it) }
    }
}
androidComponents {
    onVariants(selector().withName("liteRelease")) { variant ->
        // 通用 APK 压缩各 ABI 的小型原生库，由系统在安装时解压所需的一份。
        variant.packaging.jniLibs.useLegacyPackaging
            .set(true)
        tasks.named<AboutLibrariesTask>("prepareLibraryDefinitionsLiteRelease") {
            excludeFields.add("Library.description")
        }
    }
    onVariants(selector().withFlavor("version" to "lite")) { variant ->
        // Lite 按需获取 KaTeX，不随包携带默认字体。
        variant.androidResources.ignoreAssetsPatterns.add("com.hrm.latex.fonts.katex.resources")
    }
}

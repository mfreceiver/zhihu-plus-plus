# Zhihu++

[![Release](https://img.shields.io/github/v/release/mfreceiver/zhihu-plus-plus)](https://github.com/mfreceiver/zhihu-plus-plus/releases)
[![License](https://img.shields.io/badge/license-AGPL--3.0--only-blue)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android-lightgrey)

基于 [zly2006/zhihu-plus-plus](https://github.com/zly2006/zhihu-plus-plus) 的个人维护分支，仅构建 Android Lite 版。专注去广告、无推广与简洁阅读体验，推荐筛选与内容过滤在本地完成。

## 下载

- 所有版本：[GitHub Releases](https://github.com/mfreceiver/zhihu-plus-plus/releases)
- 最新正式版固定链接：[releases/latest](https://github.com/mfreceiver/zhihu-plus-plus/releases/latest)
- 安装包命名：`zhihu-plus-plus-<版本>-android-lite-release.apk`（包名 `cn.vectory.zhipp`，最低 Android 8.1 / API 27）

应用内「系统与更新」提供轻量检查更新：仅调用 GitHub `releases/latest` 比对版本号并跳转发布页，不下载、不安装。新版本下载后直接覆盖安装（同签名密钥）。

> Lite 版不含离线语义推理；如需自定义皮肤，可在设置中切换 Material 3 Expressive 与 Miuix。

## 功能

- 登录与账号：手机验证码、扫码、手动导入 Cookie 登录
- 信息流与推荐：Web / 安卓 / 本地 / 混合推荐，可切换登录与未登录推荐
- 频道与发现：关注（推荐 / 动态）、热榜、知乎日报、搜索与多维筛选
- 过滤与屏蔽：屏蔽盐选付费内容、质量过滤、屏蔽词（支持正则）、屏蔽用户与话题、反向屏蔽、导出/导入规则
- 内容阅读：回答、文章、问题详情、想法（Pin）、收藏夹、历史记录与视频播放
- 辅助阅读：朗读、无水印图片保存、回答切换手势、沉浸式阅读、AI 总结、LaTeX 公式渲染
- 导出与笔记：导出 PDF / 图片 / Markdown / HTML（支持整夹导出），长按划线高亮与句评
- 内容创作：写/改回答、发文章、发想法、提问，支持 Markdown 编辑与本地草稿
- 社区互动：个人主页、关注/拉黑、话题页、赞同者列表、评论与段评、通知筛选与私信
- 外观与皮肤：Material 3 Expressive 与 Miuix（HyperOS 风格）双皮肤、自定义主题色、AMOLED 纯黑与玻璃模糊效果
- 备份与同步：WebDAV 同步备份与恢复屏蔽列表和应用设置
- 协议兼容：zse96 v2 签名算法与模拟安卓端 API 调用
- 便捷操作：Deep Link 与剪贴板识别、二维码扫码、防沉迷提醒、翻页手势/快捷键与自定义初始页

## 开发

- 协作约定与构建、验证边界见 [AGENTS.md](AGENTS.md)
- 构建环境、变体与发版说明见 [docs/development.md](docs/development.md)

## 许可证

本项目以 [AGPL-3.0-only](LICENSE) 许可发布。

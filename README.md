# Zhihu++

知乎的第三方 Android Lite 客户端，支持本地内容过滤、阅读和导出。当前正式版为 0.32.1-lite.17，需要 Android 8.1（API 27）或更高版本。

基于 [zly2006/zhihu-plus-plus](https://github.com/zly2006/zhihu-plus-plus) 的个人维护分支，仅构建 Android Lite。

[下载最新正式版](https://github.com/mfreceiver/zhihu-plus-plus/releases/latest) · [所有版本](https://github.com/mfreceiver/zhihu-plus-plus/releases) · [功能与使用](docs/features.md)

## 下载

1. 从发布页下载 `zhihu-plus-plus-<版本>-android-lite-release.apk` 并安装。
2. 打开应用，按需登录或使用未登录推荐，开始浏览内容。

包名为 `cn.vectory.zhipp`；旧版只有在签名密钥相同时才能覆盖安装。Lite 不含离线语义推理。
在「设置 → 系统与更新」可检查新版并打开发布页；应用不会自动下载或安装。

## 功能

- **过滤**：本地质量过滤、屏蔽词、用户与话题，支持规则导入和导出。
- **阅读**：浏览回答、文章、想法及收藏夹，支持朗读和自定义外观。
- **导出**：将内容导出为 PDF、图片、Markdown 或 HTML，支持收藏夹导出。

更多功能及协议兼容说明见[功能与使用](docs/features.md)。

## 开发

- [协作约定](AGENTS.md)
- [构建、维护与发版说明](docs/development.md)

## 许可证

本项目以 [AGPL-3.0-only](LICENSE) 许可发布。

# 开发与维护

## 构建环境

- 使用正式版 Eclipse Temurin JDK 25，`JAVA_HOME` 与 IDE 的 Gradle JDK 指向同一完整安装。
  [Daemon 配置](../gradle/gradle-daemon-jvm.properties)固定主版本 25，不自动下载；Java/Kotlin 工具链及 JVM 字节码目标由[版本目录](../gradle/libs.versions.toml)的 `jvm` 统一为 25。
- Android 由 D8/R8 转为 DEX，JDK 升级不改变 `minSdk`，也不表示 Android 提供全部 Java 25 API。
- 打包另需 Git。Android 需项目指定 SDK（版本见版本目录）；Lite 不含 ONNX、NDK 与 Rust，不需要 Node.js、Xcode 或 Python。
- Kotlin 固定正式版 2.5.0；主工程、`build-logic`、Compose 编译插件及 serialization 编译插件共用版本目录。
  当前使用 Compose Multiplatform 1.13.0、KSP 2.3.15、kotlinx.serialization 1.13.0；[Compose 兼容规则](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html#kotlin-compatibility)要求编译插件与 Kotlin 同版，不要求运行库跟随编号。
  KSP 2 使用独立分析实现，不能按编号推断兼容；升级仍须实际编译 Room 生成代码及 Android 的 serialization 消费者。
- [Kotlin 2.5.0 官方兼容表](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html#version-compatibility)列 Gradle 8.14–9.8.1、AGP 8.8.2–9.4.1。
  仓库实际使用 Gradle 9.9.4 与 AGP 9.5.3，超出该表，已由 Android Lite Debug 构建验证；与官方兼容表不一致时仍需实际构建验证，不视为官方已保证，也不隐式降级。
- Maven 依赖版本只固定在版本目录，构建脚本引用别名，不写版本字面量；最终解析用目标变体的 `dependencyInsight` 核对，不互换 JetBrains 与 AndroidX 版本号。
  应用版本、独立脚本不是依赖，版本留在各自所有者；settings 的工具链解析插件在目录装载前解析，版本写在 `settings.gradle.kts`。
  具体工具版本以版本目录及构建配置为准。

## 本地入口

在仓库根目录执行；Windows 将 `./gradlew` 换为 `gradlew.bat`。

| 目标 | 入口 |
| --- | --- |
| Android Lite Debug APK | `./gradlew :app:assembleLiteDebug` |
| Android Lite Release APK | `./gradlew :app:assembleLiteRelease` |

Android 静态协议取证可用 [H.d 字符串解码器](../tools/decode_zhihu_strings.py)：`python -I tools/decode_zhihu_strings.py <完整字面量>`，`--self-test` 运行离线自检；不执行 APK、不读取登录数据，适用版本见脚本。

## 依赖与所有权

- 宿主或页面入口装配依赖，业务对象接收实际使用的能力；不在业务深处重新取得默认账号或存储。现有手动注入足以表达的依赖不再套容器或转发层。
- 实现包体现模块所有权：`shared-runtime` 使用 `com.github.zly2006.zhihu.runtime` 下的 `account`、`data`、`environment`、`platform`、`storage.filter`、`storage.local`；`shared-export` 的实现统一在 `com.github.zly2006.zhihu.export`，`shared-updater` 统一在 `com.github.zly2006.zhihu.updater`。领域契约、持久化模型及共享协议不跟随实现迁包，跨模块使用显式 import，不借同包省略依赖或保留旧包转发。序列化路由、Room 生成类型与资源路径保持稳定。
- `shared-domain/platform` 保留平台事实、业务能力契约及设置存储实现；`UserMessageSink`、URL/剪贴板接口不依赖窗口装配。URL 打开和剪贴板的 Compose 工厂归 `shared-ui-components/ui/platform`，内嵌网页导航与系统浏览器仍走各自原入口。窗口消息、保留型消息绑定、底层剪贴板操作及设置与通知的 Compose 工厂归 `shared-runtime`，页面环境和 UI 共用，不能让 runtime 反向依赖 UI。Android 的 Context、主线程 Toast 回退和关闭语义由 `androidMain` 独立实现。
- 文件导入与各端选择器由 `shared-runtime` 整体持有，编辑器复用同一入口；数据源仍延迟打开，大小限制、后台读取/关闭与取消反馈保持一致。设置 Compose 入口调用原平台存储工厂，保留 Context、`remember` 键和实例寿命，不复制存储或迁移文件格式。
- `shared-storage-api` 定义存储模型与 DAO，`shared-local-db` 的打开工厂只返回存储契约；Room 与 SQLite 驱动实现不进入消费者 API。`shared-runtime` 持有默认路径、实例与页面环境装配，`shared-domain` 只依赖存储契约。原子操作依赖由使用它的模块及源集直接声明。
- `shared-design-system` 不接入账号、数据库或设置存储；`shared-ui-components` 绑定账号展示投影、主题、访问导航和平台 UI，`shared-ui-base` 提供正文渲染及共享页面组件。页面与通知环境的跨端工厂均由 `shared-runtime` 装配，基础 UI 不实例化平台业务环境。评论界面、编辑和线程草稿由 `shared-feature-comments` 持有，编辑器专用查询不向其它功能暴露，`shared` 提供原位组合实现。通知和朗读复用评论协议，不依赖评论 UI 或其 ViewModel。domain 只导出业务转换所需的 Markdown parser/AST，渲染库由 UI 消费者直接声明；HTML 转换上下文按文档独立持有。
- 首页状态所有者接收同一份 `SettingsStore` 与 `ContentFilterDatabase`，过滤读取、规则变化及远端历史同步复用它们。规则读取和观察的表范围由 `FeedFilterPolicy.kt` 维护；页面仅按可见性与 `RESUMED` 生命周期订阅冷流，构造 ViewModel 不启动订阅。
- 主 tab、启动目的地和导航偏好的读取由 `shared` 的 `ZhihuMainPreferences` 持有，设置退出时原地重读，分栏偏好即时更新，不重建已加载导航状态。屏蔽规则导入／导出的 common 与平台 UI 接线属于 `shared-feature-settings` 内部能力；备份编解码和通用文件交付仍由底层共享，不把具体设置功能放进基础 UI。
- 分页模型独占可写列表，消费者取得只读快照。`PaginationViewModel` 管任务和提交边界，不要求初始 URL；`JsonPaginationViewModel` 和 `RemoteFeedViewModel` 接入单来源网络协议。本地历史、本地推荐与混合首页只复用实际需要的列表状态；在线历史直接投影自身卡片结构，不先尝试 Feed 解码。通用任务以发起时的账号客户端和分页代次校验失效，不强取默认 Web 传输。标准 JSON 解码接收已确定的序列化器，坏条目不丢掉同页其他条目，取消保持传播。自动解码日志只写数据形状和异常类型；启用首页诊断的入口从当前 ViewModel 复制最多 100 条、总计不超过 1 MiB 的已脱敏 JSON，不持久化原始响应。
- 作者屏蔽写入通过 `ContentBlocklistEnvironment`；存储能力必须显式实现，持久化成功后才通知规则失效，不以默认空集合或空写入掩盖漏接依赖。分页展示设置来自 `FeedDisplayEnvironment`，本地推荐 DAO 和阅读队列已读查询从入口注入；取消继续传播。
- 详情内存缓存归请求客户端持有，关闭客户端时失效并释放；不会通过全局 Map 保留旧客户端或账号关系。只读缓存查询不伪装成返回空值的加载请求，过期按单调时钟计算。
- 自己创建子 ViewModel 的业务所有者使用独立 `ViewModelStore` 完整清理；只取消 `viewModelScope` 不能替代 `onCleared` 和 closeable 释放。借入的访问状态不归账号子 store 销毁。
- 内容详情通过 `ContentOpenEnvironment` 记录可回访历史及开阅事件。`LocalHistoryStorage` 显式接收文件与设置，runtime 装配默认实例，详情和历史页面复用同一来源；`LocalHistoryStorage.recordVisit` 在同一容错范围内取得存储并写入；初始化或保存失败不替换已加载正文，取消不吞掉。白名单、禁用记录与懒清理仍由历史存储负责，导航入口不代替详情成功时机。
- 页面与导出环境绑定创建时的非空 client，游客也使用明确的 client，不用可空账号加裸 HTTP 后备路径。普通请求走账号请求入口，长流在所属 client 的操作范围内消费；切号取消旧任务，写请求不重放。文章导出由 `shared-export` 的 `rememberArticleExportEnvironment` 装配独立能力，收藏夹导出工厂和模板资源同属该模块；平台只借用 client，不复制账号或关闭借用客户端。PDF 交付后端按 `androidMain` 源集隔离，独立替换或裁剪有实际消费者时再拆制品，不把依赖改为 `compileOnly` 转嫁缺失。
- `AppLog` 统一承担诊断输出的异常边界，平台只实现日志出口；普通输出失败不改变业务结果，致命错误不吞掉，也不递归记录日志自身的失败。业务调用方不再嵌套防御日志异常。
- 回答切换状态由 `shared-runtime` 按客户端共享，随旧客户端释放；账号子 store 在 UI 主线程清理，不再为失效客户端装配业务模型。回答切换提交前核对当前客户端、来源和访问条目。
- Android 使用 Room 3 和 SQLite 2.7 的异步连接及迁移 API，保留原数据库路径，通过版本迁移保留 Room 2 数据，并使用系统 `AndroidSQLiteDriver`。本地内容数据库通过 `LocalDatabaseInitializationException` 区分初始化和业务读取失败，不匹配 Room 的错误文案。
- 长连接响应在 Ktor `prepare…().execute {}` 范围内消费，不用普通请求先缓存全文再伪流式读取。显式 `Accept` 通过 `ContentTypeMergeStrategy.SkipIfPresent` 保留；摘要的内容与失败反馈均核对任务及账号归属，取消释放响应。
- 收藏夹导出独立读取完整列表，自持游标、标题快照与条目，不驱动 UI 分页或修改刷新、随机浏览状态；循环游标或非终页缺失 next 时停止，不交付半份列表。同一页面只运行一个导出任务，取消后不接收旧进度，并复位自己的未完成状态。它不保证服务器并发增删下的强一致快照。
- 图片保存／分享的接口、`expect/actual` 和 Compose 装配位于 `shared-ui-components/ui/platform`；入口显式传入 Client，独立图片窗口继续传递同一 Client，异步流程不重新读取 Store。Android WebView 图片菜单复用组合绑定的回调，不启动全局图片任务。文件获取、权限和交付属于原 Client 的操作范围；取消不显示成普通失败，系统交付前核对归属。
- Android MediaStore/缓存交付由 `shared-runtime` 提供，普通图片与文章导出复用；`shared-export` 持有生成图片的渲染、预览与交付编排，依赖纯设计系统 `shared-design-system`，不依赖 `shared-ui-components`。Android 的 HTML 资源读取、权限及文件交付，和 WebView 准备、位图捕获及清理，均由 `shared-export/androidMain` 实现；domain 只声明高层导出动作。模板水平内边距与图片视口用同一个值。图片站点的无凭据下载、文件类型/预算校验及文件保留策略不因模块迁移改变；账号操作只借用传输与共享引擎。
- 图片与语音上传直接共用 `shared-editor/commonMain` 协议实现，整条申请、OSS 上传与轮询属于发起时的账号操作范围；平台差异只留在选图、录音和传输层。想法的话题推荐、远端草稿保存与发布由绑定原 Client 的 `ZhihuPinApi` 持有，wire DTO 与解析不向页面公开；页面只负责编辑快照、本地草稿、查询节流、反馈及导航，不增加写请求重试。
- 剪贴板导出等待平台确认写入，再反馈成功与关闭弹层；失败保留原界面，取消不作为导出失败。朗读宿主和文章操作共用 `ReadingPlayerController`，不维护单篇朗读状态；首次播放才初始化引擎；播放器控制与回调串行执行。

### 账号域职责

账号业务在 `shared-domain/account` 内按状态不变量和生命周期分工；账号 Compose 注入归 `shared-runtime`，业务对象不读取组合树。不为文件拆分新增 Gradle 模块或通用服务层。

| 所有者 / 边界 | 职责 |
| --- | --- |
| `ZhihuAccountStore` | 应用级账号选择、客户端替换、登录结果提交、存储观察和共享引擎寿命；Cookie 与移动端登录共用提交路径 |
| `ZhihuAccountState` | 内部唯一持久状态；接收新会话时建立自有快照，使用同一账号事务，先写存储再发布只读 `StateFlow`，冲突交回 Store 重载 |
| `ZhihuAccountClient` | 当前客户端的有效性、请求和长操作范围、关闭订阅、会话刷新与登录/过期提示 |
| `ZhihuAccountTransports` | 内部 Web/Mobile/无登录凭据传输、签名插件、Cookie 工作集和匿名初始化；不暴露可写 Cookie Map，不关闭借用引擎 |
| `ZhihuRequestIdentity` / `ZhihuRequestProtocol` | 在途凭据归属与发送边界；凭据不进入身份对象的 `toString`，不可信目标、图片 API 和无授权路径不能取得当前 Bearer |
| `ZhihuIdentityProtocol` | 候选登录资料读取、身份令牌解析和资料匹配，返回候选结果而不选择或持久化账号 |
| `ZhihuCredentialRefresher` / `ZhihuMobileSessionProtocol` | 账号槽位的续期互斥与节流、移动端续期协议；新凭据经 Store 核对原槽位和刷新令牌后提交 |
| `HumanVerification` | 单个客户端的人机验证阶段、候选凭据和确认流程；UI 直接使用此对象，不经 Client 旧方法转发 |
| `shared-runtime` 的 `AccountStoreComposition` | 宿主提供 Store，页面环境与 UI 入口从组合树读取；不创建账号状态或第二套默认实例 |

`ZhihuAccountSession.cookies` 对外为只读 `Map`，传输和候选登录各自持有可写 Cookie 工作集。`ZhihuAccountState` 在提交前复制新接收的 Cookie、原始资料 JSON 容器和待恢复评论身份，持久化与发布使用同一份快照；未变化的账号和会话保留引用，不能让无关更新触发评论身份恢复的来源变更判断。存储加载直接解码出自有数据，读取会话不反复复制。

会话、账号集合和登录凭据 DTO 的 `toString()` 只输出固定脱敏标识或非敏感结构信息，不展开 Cookie、Token、扫码链接、设备标识及原始 JSON。嵌套结果沿用子对象的安全输出；序列化、`copy`、相等性及协议字段保持不变，不用诊断输出替代持久化或协议编码。

`HumanVerificationState` 只暴露阶段和验证地址。候选 Cookie 私有保存，验证页通过 `cookiesForPage()` 获取副本；完成时核对发起客户端及同一次验证，合并本次改变的 Cookie。候选验证不替换活动登录凭据，成功后仅将非登录验证 Cookie 提交到游客状态。请求失败归属仍由发送时捕获的身份决定，不借用迟到回调发生时的新会话。

登录和身份切换先在锁外读取并校验候选资料，提交时在账号事务内再次检查原客户端、取消状态和人机验证阶段。迟到登录返回 `false`，成功反馈由实际登录入口显式发布；身份切换继续替换原账号槽位。候选传输在操作结束时关闭，不能借用活动客户端的 Cookie 工作集。

Cookie 持久化和账号状态共用 `shared-core` 的 `AccountSessionLock`。旧 client 与详情缓存先在锁内失效，回调、任务取消和传输释放在最外层事务解锁后按登记顺序执行；Cookie 保存冲突和子 ViewModel 的释放同样经过此边界，不在内层解锁后假定已经退出事务。普通回调失败汇总固定诊断，Store 自有资源的关闭失败继续传播；已有业务异常不被释放异常覆盖。锁、嵌套深度和待释放队列共同维护一个不变量，不拆成独立协调器。

首次关闭者完成本批释放后返回，并发重复关闭只确认已失效，不等待别的线程回调；共享 HTTP 引擎在客户端和 Store 观察者的释放批次全部结束后关闭，重入不能提前关闭引擎。登录和 WebDAV 模块可以借用 Store 引擎，不取得关闭权。匿名初始化在同一事务内登记初始化任务并创建对应传输，网络操作在锁外执行，避免关闭漏掉迟建资源。

## Android 变体

`app` 只有 `lite` 一种 flavor（默认包型），applicationId 为 `cn.vectory.zhipp`，最低 API 27，编译 SDK 从共享约定继承，以 [app 构建脚本](../app/build.gradle.kts)及共享约定为准；它不改变 targetSdk 或最低系统版本。
共享 Android 代码放 `androidMain`，Lite 专属实现放 `androidLite`，换肤实现从 `miuixThemeMain` 接入。Debug APK 在 `app/build/outputs/apk/lite/debug/`，Release 用 `:app:assembleLiteRelease`：提供 `signingKey`（Base64 编码的密钥库）、`keyStorePassword`、`keyAlias`、`keyPassword` 环境变量时生成签名包，否则不签名；密钥库和口令不提交。本地发版时从 `pass` 读取 `android/release-shared/{store-file,store-password,key-alias,key-password}` 无回显注入上述环境变量（其中 `signingKey` 对 `store-file` 指向的文件做 `base64 -w0` 编码），打包后用 `apksigner verify --print-certs` 核对与上一正式版签名证书指纹一致再发布 GitHub Release：标签与 `app.versionName` 一致（如 `0.32.1-lite.11`），安装包命名为 `zhihu-plus-plus-<版本>-android-lite-release.apk`；发版时不要勾选 pre-release，否则 `releases/latest` 不会返回该版本）。
`zhihuAndroidVariant` 只接受 `lite`；未指定时默认 Lite，其他值报错。Full 的 flavor、`androidFull` 源集与 ONNX 依赖已随非 Android 平台一并关闭，相关目录仅保留在磁盘，不参与编译。

需要更小的分发包时，用 Android SDK Build Tools 的 `zipalign -z -P 16 4 <未签名.apk> <压缩.apk>` 生成副本。用 `zipalign -c -P 16 4 <压缩.apk>` 检查对齐，正式签名放在压缩之后。

### F-Droid

- 商店信息放在 `fastlane/metadata/android/<语言>/`，`en-US` 必须存在，缺图的语言回落到 `en-US`。每次发版按新的 `app.versionCode` 补 `changelogs/<versionCode>.txt`（每种语言 500 字以内）。中英文记录同一版的用户可见变化，Release 正文以这些记录为事实来源，突出升级操作和使用影响；校验值放在包信息中。内容缺失或仅为占位文字时先核实，不发布空正文。
- F-Droid 用 `gradle.properties` 的 `app.versionName` / `app.versionCode` 与纯数字标签检查更新，改版本号的方式不要偏离这两行。
- Release APK 不写入签名块里的依赖清单（`dependenciesInfo`），否则第三方源无法复核。
- 轻量检查更新：`shared-updater` 仅调用 GitHub `releases/latest` 比对版本并跳转发布页，不下载、不安装，也不声明 `REQUEST_INSTALL_PACKAGES`。新版本通过重新安装同一密钥签名的 APK 更新，签名变更会导致无法覆盖安装。

## 比较发布包体积

- Android 用相同包型、ABI、签名状态和压缩方式的 Release APK 做对照。APK Analyzer 可定位 `classes*.dex`、`assets/`、`res/` 和 `lib/` 的变化。统计下载大小时取 ZIP 条目的压缩字节数，整包还包含目录、签名和对齐开销。
- 分析 DEX 时，为每个 APK 配对同次 R8 构建的 `mapping.txt`。内联和类合并会改变字节的源码归属。估算某个功能的成本时只改变该功能，再比较两个完整 APK 的字节数。

## 依赖维护

- 优先官方 Maven 和公开 API；HRM 使用官方发布构件，不依赖私有 Maven。
- MIUIX 图标的二进制及元数据校验见 [verification-metadata.xml](../gradle/verification-metadata.xml)，依赖报告不代替制品校验。
- Android 音视频与朗读通知使用平台 `MediaPlayer` / `MediaSession` / `MediaStyle`。
- 上游原测试不替代应用消费者的验证，不修改原测试或 golden；应用 Markdown 的[缓存与布局契约](markdown-library-dependency.md#缓存与布局契约)独立保留。

## 测试与 CI 职责

- **长期回归按零基建立，逐项证明必要。** 新增用例先说明它防止的具体损失、经过的真实入口和可观察结果，再决定是否建立；“已有独有断言”“暂时没有替代”或“属于安全领域”都不是保留理由。
  按失败后果、复发可能与维护成本取舍，用例数量由最小独立场景决定，不设覆盖率或数量指标，也不设永久免删类别。
- 普通字段投影、默认值、文案、版本排序、对象构造、页面状态重置和内部调度时序不建立永久测试。新增功能、修复 issue 或允许 mock 不自动产生用例；重构没有新的风险证据时也不自动补测。
- 可删除低收益用例及冗余断言；删除时核对真实调用方与断言，同步清理独占 helper、资源、依赖及 CI 引用，并说明接受的覆盖损失。
- 不因失败删测试、不降低断言阈值，不用合并方法、循环或隐藏套件掩盖职责；运行时校验、权限及业务规则不变。设备与真实账号边界见[协作说明](../AGENTS.md#构建与验证)。

### 负责范围

| 入口／负责方 | 职责 |
| --- | --- |
| 应用回归 | 防止具体数据与凭据损失的最小用例：账号文件保存、换号后的请求归属、凭据边界、备份恢复；留在实际所有者模块，优先 common，不默认整套设备回归 |
| PR／Build Check | 编译 Android Lite Debug APK，PR 另检查格式；不重复发布打包，不运行设备测试 |
| Release 构建 | 产物与签名隔离，不重复格式检查或整套应用回归 |

### 执行与门禁

- 现有仓库未配置 GitHub Actions 工作流；恢复工作流时按以下职责设置：仅改动工作流列为文档的路径时跳过构建，其余改动一律运行 `ktlintCheck` 与 `:app:assembleLiteDebug`。聚合门禁保留 `android-instrument-tests` / `Mock Instrumented Tests` 名称以兼容分支保护，汇总所选检查，不运行应用设备测试。
- 门禁只接受选定任务成功、未选任务跳过；系统故障与产品失败分别报告，不用忽略失败或重试掩盖。
- PR 只检查格式与 Debug 构建，不覆盖仅在 Release 打包或优化时出现的问题，未纳入回归的行为需定向验收。

### Kotlin 格式检查

修改 Kotlin 源码或 Gradle Kotlin DSL 后，在仓库根目录运行与 PR 相同的 `ktlintCheck`。发现格式问题时，只对报告指出的模块运行 `ktlintFormat`，检查差异并复跑 `ktlintCheck` 再推送。格式化未能修正的规则按报告位置手动处理，不关闭规则或跳过检查。

```bash
./gradlew ktlintCheck
./gradlew :shared-ui-base:ktlintFormat  # 示例：只格式化报错的模块
```

Windows 可用 `gradlew.bat`。模块统一应用 `zhihu.formatting`，根任务聚合手写源码和构建脚本；未参与构建的源码目录仍受检查，不要求当前能编译这些目标。格式输入不关联 KSP 或 Compose 资源生成任务，也不检查生成文件。格式通过不等于 Android 编译或行为验收通过。

### 手动构建与打包

在仓库根目录运行 `./gradlew :app:assembleLiteDebug` 构建 Android Lite Debug APK；该命令不执行设备回归、启动应用或部署服务。

文件存在、归档检查或构建成功不能证明启动、通知、录音、导出或账号写入可用；运行中任务标为“构建中”，不得预报成功。

### 清理与验证

清理前备份，读清断言和调用方；删除后同步清理独占 helper、资源、依赖及 CI 引用，仍有消费者的 helper 与必要契约文档不随目录一刀切删除。
保留许可证、来源及必要协议说明，不留下统计快照、个人路径、历史进度或修复故事。
按改动选最小检查：纯删除核对引用、diff 和必要编译，修改驱动或 CI 判断才定向验证；不默认全量、多变体、多设备重跑，不为删测试新建框架。
作者解释保留价值及覆盖损失，评审者核对重复和成本，CI 只执行已选检查；实际页面验收不等于新增永久用例，编译成功和旧报告不代替本次行为通过。

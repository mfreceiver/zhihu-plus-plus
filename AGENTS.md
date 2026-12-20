# Zhihu++ 协作说明

本仓库只维护 Android Lite：业务与界面仍按 Kotlin Multiplatform 和 Compose Multiplatform 组织，但只编译 Android 目标。上游的桌面 JVM、macOS、iOS、Web 宿主和 Android Full 的源码留在磁盘上，不参与构建；不要在共享代码中恢复对这些目标的依赖。

## 改动范围

- 先读目标源码、调用方及相关测试，对照正确基线检查 diff。保留工作树中的其他改动；提交、推送、PR、合并及其他远端写操作均需本次任务授权。
- 只实现已确认的需求或缺陷，不顺带改默认偏好、扩展废弃路径或增加猜测性兼容。重构须保留展示时机、异步处理、失败反馈和原有交互；结构更整齐不等于可以改产品策略。证据不足就说明缺什么，不把推测写成根因，也不擅自简化设计。
- 已授权且无阻塞时直接完成，不重复请求通用审批。只有无法从源码、需求或合理默认值判断的产品决策才询问。
- 优先现有组件、底层 API 和官方实现。只有独立语义、共享不变量或平台边界需要时才抽 helper；删除薄包装同步处理调用方，不换名再包一层。
- 文档只留当前方法、原则和必要原因，不存开发日记、会话日志、个人路径或单机测量数字。本地工具配置用参数或用户级配置，不为不存在的目录添加共享 ignore。
- “用户记忆目录”指当前工具管理的用户级记忆存储，不指定路径或文件名，也不在仓库另建记忆目录。只保存对后续任务有用的稳定偏好和有效约束；临时进度留在会话，记忆不可用时直接说明。

## 项目结构

| 位置 | 职责 |
| --- | --- |
| `app` | Android 宿主；仅保留 `lite` flavor，applicationId 为 `cn.vectory.zhipp` |
| `shared-core`、`shared-domain` | 基础模型与路由、账号及业务状态 |
| `shared-storage-api`、`shared-local-db`、`shared-runtime` | 存储契约、Room 实现、默认存储与页面环境装配 |
| `shared-design-system`、`shared-ui-*` | 纯主题与基础控件、业务绑定组件及组合 UI |
| `shared-export` | 文章与收藏夹导出、Android 交付实现及导出资源 |
| `shared-editor`、`shared-reading` | 共享编辑与阅读 |
| `shared-feature-*`、`shared` | 功能页面与应用装配 |
| `shared-updater` | 轻量检查更新：仅调用 GitHub `releases/latest` 比对版本并跳转发布页，不下载、不安装 |
| `desktopApp`、`macosApp`、`macosUiDebug`、`iosApp`、`webApp` | 上游的 JVM、macOS 原生、SwiftUI 与 Kotlin/Wasm 宿主；已关闭，源码留档，不参与构建与打包 |
| `sentence_embeddings`、`rs-hf-tokenizer`、`rs-zse-sign` | Android Full 的 tokenizer、句向量推理及签名的历史 Rust 实现；已随 Full 关闭或仅留档，不参与构建与打包 |

## 代码约定

- 模型使用 `camelCase`；知乎入站 JSON 经 `ZhihuJson.decodeJson()` 转换 `snake_case`，不用手工改键或入站 `@SerialName` 绕过。已验证的出站字段和序列化类型标识不受此限。
- 请求使用当前账号客户端，沿用接口的签名、请求头和 UA；字段与 include 按[知乎验证](.agents/skills/zhihu-reproduce/SKILL.md)核对，优先已有列表和详情，证据充分才加请求。Android APK 内的协议字符串可用 `python -I tools/decode_zhihu_strings.py <完整字面量>` 离线还原；适用样本与限制见脚本，不执行 APK、不读取登录数据。
- 会话、客户端、数据库各有明确所有者；切账号时替换并关闭旧客户端，不维护第二份凭据或状态镜像。测试替身使用独立可关闭对象，不用进程级 override 改写生产规则。
- 状态按不变量和生命周期组织；草稿、滚动位置和返回上下文由可跨关闭或导航保留的所有者持有。跨平台修改由同一负责人完整处理 common 声明、调用方和平台实现，不支持时明确禁用或失败，不用静默 no-op 冒充支持。
- UI、导航、按钮和设置改动先读 [UI 开发指南](docs/ai-ui-design-guide.md)。修复责任组件及共享调用方，不绕开合法输入；新宿主复用共享页面，不复制业务模型。
- 通知修复不改变 opt-in 默认值。线上写入必须走获准的后台接口并读回，seed 或本地源码修改不算线上写入。质量过滤使用统一配置结构，每条既有规则保留配置入口。
- 性能优化按[性能与行为回归](.agents/skills/zhihu-performance-regression-review/SKILL.md)检查真实路径成本，保留选择、导航与状态契约。依赖采用官方 Maven 制品和公开 API，不依赖私有 Maven 或未合并快照，维护流程见[依赖维护](docs/development.md#依赖维护)；Markdown 边界见[依赖说明](docs/markdown-library-dependency.md)。
- 注释保留用途、原理、协议、安全和兼容原因，不写流水账或虚构来源。Kotlin 用 KDoc、Rust 用 rustdoc，字段语义用中文。自有 `.kt`、`.kts` 保留完整 AGPLv3 头；其他文件按用途判断，独立脚本和原生源码保留，翻译、资源、普通配置、文档和锁文件不逐文件加头。第三方署名、原许可及分发声明不删。
- 优先当前编译器已稳定、无需实验开关的 Kotlin 语法和标准库；保持求值次数、短路顺序与业务状态。内部接口不为旧调用保留转发层，有调用方就一起迁移；持久数据与外部协议的兼容按明确支持范围判断。升级按官方制品和平台兼容要求，不以预览版或隐式降级追版本。
- 类型与函数使用 import，不散落全限定名或把领域名 alias 回通用旧名；同名冲突优先把类型及文件改成明确的领域名称。单处薄包装可内联，重复逻辑按实际职责共享；不因已有调用而保留不合理结构，也不为删除旧接口新造无用工具层。

## 构建与验证

- **按改动选择最小验证范围，只保留值得长期回归的测试。** 文档和注释核对内容、引用与 diff；代码按需编译受影响的模块和目标。不默认打包、安装、全仓格式化或新增测试。长期回归的准入和清理见[测试与 CI 职责](docs/development.md#测试与-ci-职责)，修复问题或允许 mock 不等于必须新增永久用例。
- 构建环境见[开发说明](docs/development.md#构建环境)；Android 只有 Lite 一种[变体](docs/development.md#android-变体)，Debug APK 由 `./gradlew :app:assembleLiteDebug` 生成；Release 用 `:app:assembleLiteRelease`，签名只经 `signingKey`、`keyStorePassword`、`keyAlias`、`keyPassword` 环境变量提供（本地发版从 `pass` 的 `android/release-shared/{store-file,store-password,key-alias,key-password}` 无回显注入），密钥库和口令不写入仓库。
- 设备验证只用获准且匹配的 AVD，不用真机；明确 `ANDROID_SERIAL`，未指定时仅接受唯一连接设备。不自行创建 AVD、下载系统镜像、重启共享 ADB 或清应用数据。按需使用 [Android 部署](.agents/skills/launch-on-device/SKILL.md)或 [UI 测试](.agents/skills/ui-test/SKILL.md)。
- UI 检查从实际入口开始，按当前语义定位并等待目标状态，不以固定延时代替业务终态。布局看目标截图，真实窗口和输入法不能用离屏回调替代。独立文案与操作评估使用[界面可用性评审](.agents/skills/ui-usability-review/SKILL.md)。
- 登录、设备、网络和 CI 阻塞如实报告。获准触发的 CI 跟踪至终态，本地结果不报成远端通过；未验证的范围明确说明。

## 审查与 PR

- 修改后 review 行为、默认值、调用方、平台实现、重复代码、测试价值及异常产物；未经本次明确指示不提交或合并。
- 小任务直接完成。确需分工时先划定文件、交付物和验证范围，工具与模型沿用会话配置。主代理协调资源和验收，不接管用户已明确交给负责人的实现或发布。
- 新建 worktree 前核实目标仓库的最新默认分支，不把 fork 的个人远端当上游；放在 `.worktrees/` 下。指定当前工作树时不搬动或回退；不提交个人 SDK 路径，不默认改 Gradle 缓存或编译策略。
- 仅清理能以会话、PID/父进程、worktree 或唯一命令确认属于本任务的进程，并确认终态；不按进程名批量停止，不运行影响其他构建的全局 daemon 停止命令。
- 提交按可独立审阅和回退的完整改动拆分，不混无关内容，也不拆成无法编译的跨平台半套实现；共享提交用后续提交修正，不擅改历史。
- PR 基于目标仓库确认的基线；中文标题和正文，前缀按变化选 `feat:`、`fix:` 或 `refactor:`，解决指定 issue 写 `Resolves #<编号>`。按 [PR 模板](.github/PULL_REQUEST_TEMPLATE.md)披露 AI 与实际验证，UI 证据按 [PR 截图](.agents/skills/github-pr-assets/SKILL.md)处理，提交后读回语言、分支、关联与资产。
- 不提交账号、密钥、本地 Maven、修改后的上游源码、构建缓存或临时取证产物。

## Kotlin 扫描工具

按需在项目根目录运行；输出放仓外，参数见 `--help`：

```bash
python3 tools/scan_low_call_functions.py --root . --max-calls 2 --output '<低调用候选 TSV 路径>'
python3 tools/find_similar_kotlin_functions.py --root . --threshold 0.82 --output '<相似函数 TSV 路径>'
```

扫描默认排除测试、构建输出和 worktree，`--include-tests` 可纳入测试。结果只是候选：删除前查真实调用，包括反射、框架、Java、生成代码、`expect/actual`、override、Room/序列化及导航；稳定测试 tag 和解释复杂语法的函数也不能只按次数删除。

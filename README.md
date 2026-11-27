# PersonalAgent

PersonalAgent 是一款以自然语言对话为核心入口的个人事务助理 Android 应用。正式版 v1.0 已实现：一句话创建、修改、取消、完成日程与条目，日程日/周看板，提醒与常驻状态条，图片与表格识别，查询与空闲排期，长期记忆，以及多模型服务与本地数据安全。

> 当前版本：v1.0 正式版（versionCode 1，versionName 1.0）。

> 本仓库为纯源码分发版本，不包含内部开发规则、验收记录与辅助开发文档。

## 当前状态

| 项 | 状态 |
|---|---|
| 版本 | v1.0 正式版（versionCode 1） |
| 可运行形态 | 对话 / 日程 / 记忆 / 设置 四个 Tab；四类条目增删改查与归档；日视图与周视图；提醒与常驻状态条；图片与表格识别；查询 / 空闲 / 评审；记忆分类管理与手动添加；多模型档案 |
| v1.0 未包含 | 语音播报、备份导入导出、协议门与授权撤回；语音与备份在设置页「通用与数据」保留占位 |
| 下阶段方向 | 语音播报、数据备份与恢复、协议与数据合规 |

v1.0 已交付的能力：

- **对话式事务**：创建、修改、取消、完成、删除、查询；一句话多意图拆条；确认卡片逐条勾选；澄清追问与候选选择；冻结卡片留痕；停止生成与失败重试；图片与表格截图识别。
- **条目与日程**：日程 / 待办 / 计划 / 心愿四类统一管理；表单全属性；重复规则与实例展开；归档与恢复；日/周视图；当天主卡片与秒级倒计时；冲突与紧邻提示。
- **提醒与常驻**：到点提醒与提前量；通知上标记完成、延后 10 分钟；提醒总开关；重启、系统时间变更、条目改期后自动重算；常驻状态条五态；通知权限、电池白名单、厂商自启动与精确提醒引导。
- **长期记忆**：偏好 / 联系人 / 纪念日 / 备注四类记忆；对话中自动写入、更正与删除；记忆页按分类浏览，支持手动新增与编辑。
- **模型服务**：DeepSeek、智谱 GLM、自定义 OpenAI 兼容服务；多档案切换；连通性测试；深度思考开关；助手头像随模型变化。
- **数据安全**：API Key 经 Android Keystore（AES-GCM）加密存储；服务地址强制 HTTPS；数据默认保存在本机。

## 技术栈

| 关注点 | 选型 |
|---|---|
| 语言 / UI | Kotlin 2.0.21、Jetpack Compose、Material3 |
| 架构 | 单模块分层 `platform/` / `domain/` / `data/` / `ui/`，手写 `AppContainer` 依赖注入 |
| 持久化 | Room 2.6.1（KSP 2.0.21-1.0.28）、DataStore Preferences 1.1.1 |
| 后台与调度 | AlarmManager（提醒、延后与常驻状态刷新）；WorkManager 2.9.0 作为依赖保留，当前未启用 Worker |
| 网络 | OkHttp 4.12.0；OpenAI 兼容协议；Function Calling 工具循环（非流式，≤16 轮） |
| 构建 | AGP 8.13.0、Gradle 8.13、compileSdk 36、targetSdk 36、minSdk 30 |
| 仓库镜像 | Maven 走阿里云，Gradle 分发包走腾讯云 |

## 项目结构

```text
PersonalAgent-by-Android/
├─ app/
│  ├─ src/main/java/org/example/personalagent/
│  │  ├─ MainActivity.kt              # 唯一 Activity，挂载 AppRoot
│  │  ├─ PersonalAgentApp.kt          # Application，持有 AppContainer
│  │  ├─ platform/                    # 容器、闹钟/通知/状态条、系统设置跳转
│  │  ├─ domain/                      # 工具循环、时间/冲突/评审/状态条等
│  │  ├─ data/                        # Room、DataStore、仓库实现
│  │  └─ ui/                          # AppRoot、四个 Tab、设置/编辑/归档页
│  ├─ src/main/res/                   # 资源、主题、图标与字符串
│  ├─ src/main/AndroidManifest.xml
│  ├─ src/test/                       # JVM 单测
│  ├─ src/androidTest/                # 设备测试（Room DAO 等）
│  ├─ schemas/                        # Room 数据库 schema 导出
│  ├─ build.gradle.kts
│  └─ proguard-rules.pro
├─ gradle/
│  ├─ libs.versions.toml              # 版本目录
│  └─ wrapper/                        # Gradle Wrapper
├─ build.gradle.kts
├─ settings.gradle.kts
├─ gradle.properties
├─ gradlew / gradlew.bat
└─ README.md
```

## 开发环境要求

- Android Studio：建议最新稳定版，以能同步 AGP 8.13 为准。
- JDK：17 或 21（推荐 21；项目字节码目标为 Java 11）。
- Android SDK：Platform 36 与对应 Build-Tools；运行设备 API 30 及以上。
- 设备：模拟器用于可控系统时间类验证；真机用于通知、精确闹钟、常驻通知、厂商自启动与电池优化验证。
- 网络：可访问阿里云 Maven 与腾讯 Gradle 镜像；不要改回官方海外源。

## 导入 Android Studio 并构建

### 1. 获取代码

远程仓库：`https://github.com/Phillight502/PersonalAgent-by-Android.git`，主分支 `main`。

```bash
git clone https://github.com/Phillight502/PersonalAgent-by-Android.git
cd PersonalAgent-by-Android
```

若使用本地交付的源码目录，可直接进入下一步。

### 2. 打开项目

Android Studio → Open → 选择含 `settings.gradle.kts` 的项目根目录 → 等待 Gradle Sync。首次 Sync 会下载 Gradle 8.13 与全部依赖，耗时取决于网络。

### 3. 配置 JDK 与 SDK

- Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK：选择 17 或 21。
- SDK Manager 安装 Android SDK Platform 36 与 Build-Tools。
- `local.properties` 由 AS 自动生成，已被 git 忽略。缺失时可手动创建：

```properties
# Windows
sdk.dir=C\:\\Users\\<用户名>\\AppData\\Local\\Android\\Sdk
# macOS
sdk.dir=/Users/<用户名>/Library/Android/sdk
# Linux
sdk.dir=/home/<用户名>/Android/Sdk
```

### 4. 运行

1. 启动模拟器（API 30+），或连接已开启 USB 调试的真机。
2. 选择 `app` 运行配置，点击 Run。
3. 期望现象：应用启动后停在「对话」Tab，底部四个 Tab（对话 / 日程 / 记忆 / 设置）可切换；未配置模型时对话不可用，条目、日程、记忆与设置等本地功能正常。

### 5. 首次使用配置

1. **模型服务**：设置 → 模型服务，选择 DeepSeek、智谱 GLM 或「自定义」，填写 Base URL、API Key 与文本/图片模型，点击「测试连接」。
2. **提醒与通知**：设置 → 提醒与通知，开启通知权限；建议加入电池优化白名单，并按设备情况允许自启动与精确提醒（Android 12+）。
3. **对话与确认**：设置 → 对话与确认，可分别控制创建前确认、修改/取消前确认；删除始终需要二次确认。
4. **日程偏好**：设置 → 日程偏好，设置冲突缓冲时间（0 / 15 / 30 / 60 分钟）。

### 6. 命令行构建（可选）

```bash
# Windows
gradlew.bat assembleDebug
# macOS / Linux
./gradlew assembleDebug
```

- APK 产物：`app/build/outputs/apk/debug/app-debug.apk`
- JVM 单测：`gradlew.bat test`
- 设备测试：`gradlew.bat connectedAndroidTest`（需连接设备；Room DAO 测试统一放 `androidTest`）

### 常见问题

| 现象 | 处理 |
|---|---|
| Sync 长时间卡住 | 确认可访问阿里云 / 腾讯镜像；不要改成 Google Maven 或 Maven Central 官方源 |
| SDK location not found | 创建 `local.properties` 并填写 `sdk.dir` |
| AGP 或 KSP 版本报错 | 不要自行升级或降级硬试；记录完整报错后再排查 |
| 启动仍显示旧界面 | 运行的是旧安装包，重新 Build & Run |
| 收不到提醒 | 设置 → 提醒与通知检查通知权限、电池白名单、自启动与精确提醒；同时确认系统通知渠道未被关闭 |
| 模型测试失败 | 依次检查 Base URL 是否为 HTTPS、Key 是否有效、网络是否可达、模型名是否存在 |
| 图片无法识别 | 确认当前档案已配置图片模型；自定义服务需支持 vision content |

## Git 提交与同步

- 远程仓库 `origin`：`https://github.com/Phillight502/PersonalAgent-by-Android.git`，主分支 `main`。
- 开工前执行 `git status -sb` 确认工作区；有未提交改动时先提交或确认后再操作，不要直接覆盖。
- 主分支同步使用 `git pull --rebase origin main`，保持线性历史；冲突无法处理时 `git rebase --abort` 回到拉取前状态。
- 只暂存本次相关文件，不要盲用 `git add -A`；提交前执行 `git diff --check`。
- 不要提交 `build/`、`.gradle/`、`.kotlin/`、`local.properties`、APK 产物、密钥与访问令牌。
- 禁止对 `main` 执行 `git push --force`；禁止修改 git config。
- 提交信息前缀：`feat:` 新功能、`fix:` 修复、`docs:` 文档、`chore:` 工程配置、`test:` 测试、`refactor:` 重构，后接中文简述。
- 未经明确要求，不执行 `git commit` 或 `git push`。

## 维护说明

- README 反映当前源码事实：版本状态、依赖升级或构建方式调整时同步更新。
- 源码行为以实际代码与运行结果为准；修改构建配置或依赖版本后，请重新执行完整构建与基本回归。
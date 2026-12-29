# LightSpot 多端同构方案 A：KMP 共享业务层 + Compose（Android）/ SwiftUI（macOS，本期）

> 可视化：`~/.cursor/projects/Users-kevincheung-Desktop-Cursor-LightSpot/canvases/lightspot-multiplatform-kmp-swiftui.canvas.tsx`
> 基线：`main` · 2026-10-22（应用版本以 `app/build.gradle.kts` 为准，本计划不改任何版本字段）
> 状态：**方案阶段，未授权实施**。任何阶段（含 P0）进入前须用户本轮书面授权。
> 修订记录：r1 初版；r2 写入 D1–D7 与 Apple 平台调研；r3 写入 D11；r4 写入 D3/D8/D9/D10/D11a；r5 撤销 Core AI；r6 写入 D9a / D9b；**r7（2026-10-22）范围调整**：① 本期只做 macOS 客户端，为后续 iOS 打基础；② 新增局域网多端自发现与数据同步的技术研究与接口设计；③ 新增多端架构设计约束文档的更新方案；**r8（2026-10-22）**：写入同步产品决策 S1–S5；**r10**：写入 S6（订阅源同步）、S7（两端核对校验码）、S8（连接期间实时推送）；**r11**：写入 A1（菜单栏面板 + 关窗后台运行）、A2（首版启用 App Sandbox）；按用户「现在就要做」**已完成**多端约束文档改写（正本 + Android / Apple / 同步三个分册）并扩展 `ArchitectureDocGuardTest`，守卫绿、已做反向验证。

---

## 0. 决策总表

### 0.1 本期范围（r7）

| 项 | 决策 |
|---|---|
| R1 本期交付 | **只做 macOS 客户端**（与 Android 功能对等）；iOS 客户端放到后续版本 |
| R2 iOS 基础 | 本期所有共享代码、Swift 包、设计系统、约束文档都按「iOS 可直接复用」的方式写；iOS 编译目标在 CI 里**只做编译校验**，不交付 iOS App（见 §2.4） |
| R3 局域网同步 | 后续版本做多端设备局域网自发现与数据同步（资讯内容及关联数据、向量数据）；**本期交付技术研究、接口设计、数据层同步就绪改造与原型验证**，不交付用户可用的同步功能（见 §4） |
| R4 架构约束文档 | 本期把 `docs/architecture/constraints.md` 升级为多端约束体系：共同约束 + Android / macOS 差异分册（iOS 分册在 iOS 立项时建立）（见 §5） |

### 0.2 已拍板决策（沿用，按 r7 标注本期适用性）

| 项 | 决策 | 本期 |
|---|---|---|
| 总体架构 | Kotlin Multiplatform 共享业务层；Android 保持 Jetpack Compose；Apple 端 SwiftUI | 适用 |
| 最低系统（D9b） | macOS 27+（iOS 后续同为 27+） | 适用 |
| macOS 形态 | 纯 SwiftUI 原生 macOS App（不走 Mac Catalyst） | 适用 |
| 仓库组织 | 单仓 | 适用 |
| Apple 推理后端（D9 / D9a / D11 / D11a / D12） | 只用 MNN 引擎：MNN-Metal / MNN-CoreML 自动选择，MNN-CPU 内部兜底；设置页不提供档位；模型与 Android 同一份 `.zip`；不用 Core AI（打包好的 MNN 模型无法转换） | 适用 |
| D2 桥接 | Kotlin 官方 Swift Export | 适用 |
| D3 悬浮窗替代 | Apple 端不做悬浮窗；macOS 用 `ProcessInfo` activity + Dock 进度 | 适用（macOS 部分） |
| D5 调试 CLI | Apple 端等价实现，三端共用一份命令目录 | 适用（macOS） |
| D6 iCloud | 后续加入；本期数据层同步就绪改造同时为 iCloud 预留（§4.6） | 预留 |
| D7 分发 | macOS：DMG 安装 | 适用（iOS 开发者模式安装延后） |
| D10 开发者账号 | 目前没有付费账号，后续申请 | 适用：DMG 暂不公证 |
| D1 iPad | 不纳入 | iOS 阶段再议 |
| D4 / D8 iPhone 后台 | `BGContinuedProcessingTask` 挂灵动岛；自动预向量化跟随用户主动操作 | **延后到 iOS 阶段**，调研结论保留于附录 A |

### 0.3 同步产品决策（r8 已拍板，写入 `docs/architecture/constraints-sync.md` §S0）

| # | 决策 |
|---|---|
| S1 | AI 推理结果**同步** |
| S2 | 设置的**开关、选项不同步**（每台设备独立）；云端 Key 等密钥材料不同步 |
| S3 | 设置 TAB 新增子设置页；同一局域网内经**加密广播**自主发现，用户选择设备后配对，**绑定关系落盘**；之后已绑定设备在**任意局域网**内自主发现并建连 |
| S4 | **建连后自动触发**同步 |
| S5 | Android 申请 **`ACCESS_LOCAL_NETWORK`** 运行时权限 |
| S6 | RSS 订阅源列表**同步**（r10）；抓取刷新仍由各设备自己执行，抓到的资讯按内容同步去重 |
| S7 | 配对时**两端显示并核对同一组校验码**（r10 用户确认） |
| S8 | 建连补齐后，连接期间本地新变更**实时推送**（r10，按短时间窗口合并成批） |

### 0.4 macOS 平台决策（r11 已拍板，写入 Apple 分册 M06 / M09）

| # | 决策 |
|---|---|
| A1 | **提供菜单栏常驻面板**（`MenuBarExtra`）：推理任务进度 + 同步状态与已连接设备 + 快捷操作；**关闭主窗口后继续后台运行**；设置里可关掉菜单栏图标。面板只订共享状态，快捷操作登记 CLI 命令与功能矩阵（macOS 专属） |
| A2 | **首版起启用 App Sandbox**：只开实际用到的授权（联网、用户选择的文件读写；局域网监听随同步立项开启）；导入内容复制进容器；调试命令行本机通道放进容器；禁止临时例外授权；P0 验证免费账号签名下可用 |

**当前无待决策项。**

---

## 1. 现状基线（2026-10-22 实测）

| 指标 | 值 |
|---|---|
| Gradle 模块 | 仅 `:app` |
| Kotlin | 2.4.10（Swift Export 在该版本为 Alpha；sealed 导出需 ≥ 2.4.20；2.5.0-Beta2 为 Beta） |
| Kotlin 源文件 / 行数 | 1,265 个 / 约 21 万行；`ui/` 约 9.5 万行，`data/` 约 9.4 万行 |
| `data/` Android 依赖 | 647 个文件中 235 个直接 import `android.*` / `androidx.*`（`llm` 95、`prefs` 69 为大头） |
| 列表型持久化 | `data/prefs/sql/ListSqlStore`：单个 SQLite 库，表 `entry(ns, k, ord, ts, v)`，按命名空间分区、一行一条，`v` 为 JSON；收藏 / 已读 / 稍后读 / 播客 / 推理历史等都在这里 |
| 向量持久化 | `data/llm/prevec/SqliteVectorStore`：独立 SQLite 库，表 `vec_meta` / `vec_rows(id, vector BLOB, updated_at)` / `vec_packed`；系统 SQLite 多数不开放 `loadExtension`，sqlite-vec 加载失败时走 BLOB KNN |
| 偏好 | DataStore Preferences（`androidx.datastore.preferences` 189 处引用） |
| 原生层 | `mnn_jni.cpp`、`vector_scan.cpp`、MNN 单体库、sqlite-amalgamation、sqlite-vec |
| 架构约束正本 | `docs/architecture/constraints.md`（ADR-01…ADR-22，守卫 `ArchitectureDocGuardTest`）；流程纪律 `docs/architecture/agent-process.md` |

---

## 2. 目标架构（本期：Android + macOS；iOS 可接入）

### 2.1 分层

```
┌──────────────── Android ────────────────┐ ┌──────────── macOS（本期）───────────────┐
│ :app（Compose）                          │ │ apple/LightSpot.xcodeproj → LightSpotMac │
│   ui/unified  ui/business  ui/screens    │ │   Packages/LightSpotDesign  （跨 Apple） │
│   Kyant Backdrop 液态玻璃                │ │   Packages/LightSpotFeatures（跨 Apple） │
│   androidMain actual                     │ │   LightSpotMac 壳：窗口 / 菜单 / Dock    │
└──────────────┬──────────────────────────┘ └──────────────┬───────────────────────────┘
               │ UiState / Intent                            │ Kotlin 官方 Swift Export
┌──────────────▼────────────────────────────────────────────▼───────────────────────────┐
│ :shared:presentation  UiState / Intent 契约 · 状态持有者 · 导航 typed state · CliCatalog │
│ :shared:ai            18 Runner · Router 门面 · TaskCoordinator · 队列 · prevec · 策略   │
│ :shared:sync          同步就绪：实体标识 / 混合逻辑时钟 / 变更日志接口（§4）            │
│ :shared:data          Repository · DataStore KMP · SQLite(+sqlite-vec) · Ktor            │
│ :shared:core          DisplayCopyGateway 预备层 · time · json · model · parser · 令牌    │
├────────────────────────────────────────────────────────────────────────────────────────┤
│ 平台能力接口（commonMain 声明，平台注入）：文件 · 偏好路径 · 网络状态 · 电源/热 · 密钥     │
│   后台执行与保活 · 媒体会话 · 系统 TTS · 图片解码 · 日志 · 埋点 · CLI 传输 · 局域网（后续）│
├────────────────────────────────────────────────────────────────────────────────────────┤
│ native/（C/C++ 单份源码）lightspot_c_api.h：MNN LLM / Embedding / Reranker / TTS        │
│   Android：JNI 薄包装（CPU / OpenCL）· Apple：cinterop（Metal / CoreML / CPU）           │
│   vector_scan · sqlite-amalgamation + sqlite-vec 静态链接（三端同一份）                  │
└────────────────────────────────────────────────────────────────────────────────────────┘
```

### 2.2 目录（单仓）

```
LightSpot/
  app/                        Android 应用（不改包名与行为）
  shared/{core,data,sync,ai,presentation}/
  native/                     C/C++ 统一源码 + C API + CMake（Android）/ xcframework 脚本（Apple）
  apple/
    LightSpot.xcodeproj       本期只有 LightSpotMac 目标
    Packages/LightSpotDesign/     platforms: [.macOS(.v27), .iOS(.v27)]
    Packages/LightSpotFeatures/   platforms: [.macOS(.v27), .iOS(.v27)]
    LightSpotMac/             macOS 壳（Scene、菜单命令、Dock、ProcessInfo activity、CLI 本机通道）
  design-tokens/              令牌源（JSON）→ 生成 Kotlin / Swift
  docs/architecture/          多端约束正本与分册（§5）
  docs/sync/                  局域网同步研究与协议草案（§4）
  docs/parity/                三端功能矩阵（机器可读）
  scripts/lsctl               扩展 --platform android|macos
  scripts/apple/              DMG 打包（公证步骤预留）
```

### 2.3 关键技术选型

| 领域 | Android | macOS | 共享方式 |
|---|---|---|---|
| 界面 | Jetpack Compose | SwiftUI（必要处 AppKit） | 共享 UiState 契约与令牌 |
| 液态玻璃 | Kyant Backdrop（方案 C） | 系统 `glassEffect` / `GlassEffectContainer` | 令牌对齐 blur / 折射 / 色散地板 |
| 桥接 | — | Kotlin 官方 Swift Export | Gradle `export { swift { } }` |
| 偏好 | DataStore | DataStore KMP | commonMain |
| 结构化 + 向量 | SQLite + sqlite-vec | 同一份 amalgamation + sqlite-vec 静态链接 | androidx.sqlite KMP 驱动 + 自带原生 SQLite（顺带解决 Android 系统 SQLite 不能 `loadExtension`） |
| 网络 | Ktor（OkHttp 引擎） | Ktor（Darwin 引擎） | commonMain |
| 端侧推理 | MNN CPU / OpenCL | MNN Metal / CoreML，CPU 兜底 | C API 单份源码；选择策略 commonMain |
| 播放 | Media3 + MediaSession | AVFoundation + MPNowPlayingInfoCenter / MPRemoteCommandCenter | 队列与续播规则共享 |
| 系统 TTS | TextToSpeech | AVSpeechSynthesizer → AVAudioFile 写 M4A | 分段 / 片头 / BGM 规则共享 |
| 后台与保活 | 前台服务 + Live Update + 1px 保活层 | `ProcessInfo.beginActivity` + Dock 进度 + 菜单栏常驻面板（A1）；关窗后继续后台运行 | 保活判定 commonMain |
| 密钥 | Keystore | Keychain | 平台注入 |
| 埋点 | `PerfTrace` → `android.os.Trace` | `PerfTrace` → `OSSignposter` | 段名同一套 |
| 调试 CLI | adb + `lsctl` | 本机 Unix socket + `lsctl --platform macos` | `CliCatalog` 共享 |
| 分发 | APK + `.dm` | Developer ID 签名 + Hardened Runtime + 公证 + DMG（付费账号前：开发证书 / ad-hoc 签名，不公证） | 脚本入库 |

### 2.4 为 iOS 打基础的硬约束（本期必须遵守）

1. **commonMain 零平台假设**：共享代码里不得出现「桌面 / 窗口 / 菜单 / 常驻后台」等 macOS 专属语义；平台差异全部走 §2.1 的平台能力接口，由 Swift 侧注入实现。
2. **`appleMain` 只放 macOS 与 iOS 都成立的实现**（Foundation、Security、Network.framework 等）；macOS 专属实现放 `macosMain` 或 Swift 壳层。
3. **KMP 目标包含 `iosArm64` / `iosSimulatorArm64`，CI 必须能编译通过**。为避免为 iOS 写空 `actual`（违反「禁空实现」），平台差异一律用**接口 + 注入**，不用「仅 macOS 有 actual 的 expect」。
4. **Swift 包声明 `.macOS(.v27)` 与 `.iOS(.v27)`**，CI 用 iOS 模拟器 SDK 编译 `LightSpotDesign` / `LightSpotFeatures`；macOS 专属 API 用 `#if os(macOS)` 包在壳层或适配文件里，页面主体不得出现平台条件分支（每个页面最多一个平台适配文件）。
5. **布局按尺寸类而不是按平台写**：页面以「紧凑 / 常规宽度」两档布局实现，macOS 走常规宽度；iOS 接入时复用紧凑宽度那一档。
6. **导航模型共享**：`AppShellNavigationViewModel` 的 typed state 下沉共享；macOS 用 `NavigationSplitView` 渲染，iOS 后续用 `NavigationStack` + `TabView` 渲染同一个状态。
7. **后台执行抽象成任务模型**：共享层只表达「任务、进度、可否中断、续跑点」；macOS 实现为 `ProcessInfo` activity，iOS 后续实现为 `BGContinuedProcessingTask`（附录 A 已有调研）。
8. **功能矩阵预留 iOS 列**：`docs/parity/features.yaml` 本期 iOS 列标「未立项」，守卫只校验 Android ↔ macOS 双向一致。

---

## 3. 跨端同步开发机制（P0 起建立，贯穿全程）

1. **单一事实来源**：业务规则、文案格式化、AI 编排、同步模型全部在 `shared/*`，只改一处。
2. **页面状态契约**：每页 `XxxUiState` + `XxxIntent`（commonMain，sealed 层级）；Swift 端经 `sealedType()` 穷举 `switch`，新增分支未处理在 CI 视为错误。
3. **设计令牌**：`design-tokens/*.json` 生成 Kotlin / Swift 常量；`unified-components.mdc` 冻结数值从令牌生成，冻结规则同步约束令牌文件。
4. **功能矩阵双向守卫**：Android `CliProductSurface`、macOS 页面注册表与 `features.yaml` 双向对照；平台专属能力显式标注。
5. **同一功能同一分支**：shared + Android UI + macOS UI 同一分支合并；CI 跑 Android 单测、shared 多目标单测（JVM / macOS / iOS 模拟器编译）、`xcodebuild` 与 Swift 单测。
6. **CLI 同目录**：`CliCatalog` 下沉 `shared:presentation`，`app-cli-sync.mdc` 扩展为多端。
7. **约束文档同步**：每条共同约束在两端各有守卫（Kotlin 侧 `KotlinAst`，Swift 侧 SwiftSyntax，见 §5.4）。

---

## 4. 局域网多端自发现与数据同步：技术研究与接口（R3）

> 本期交付：`docs/sync/` 研究报告与协议草案、`:shared:sync` 中**有真实调用方**的同步就绪代码（§4.6）、两端互通原型（P7）。正式同步功能（UI、配对流程、后台同步）后续单独立项。

### 4.1 目标与非目标

- **目标**：同一局域网内的 Android 手机、Mac（后续 iPhone / iPad）自动发现彼此，经用户确认配对后，双向同步资讯内容数据、关联数据与向量数据；离线可用、无服务器、端到端加密。
- **非目标（本期）**：跨网络 / 公网中继、云端同步（iCloud 见 D6）、多用户共享。

### 4.2 设备发现

| 项 | Apple（macOS / iOS） | Android | 结论 |
|---|---|---|---|
| 协议 | Bonjour（DNS-SD over mDNS），Network.framework `NWBrowser` / `NWListener` | `NsdManager`（DNS-SD） | 统一服务类型 `_lightspot._tcp`，TXT 记录带协议版本、设备 ID 摘要、能力位 |
| 权限 | macOS 15+ 本地网络隐私：`Info.plist` 必须声明 `NSLocalNetworkUsageDescription` 与 `NSBonjourServices`（`_lightspot._tcp`）；macOS **不需要** multicast 授权，iOS 需要 `com.apple.developer.networking.multicast`（仅当自行做组播） | targetSdk 37（Android 17）起**默认禁止本地网络访问**；按 S5 **声明并运行时申请 `ACCESS_LOCAL_NETWORK`**（属 NEARBY_DEVICES 权限组；同组已授权时不再弹窗），申请时机在多端同步子页内 | Manifest 改动随同步功能立项执行，**本期不改 Manifest**（含 `<queries>`） |
| 加密广播（S3） | 两种广播状态：**配对可见**（只在同步子页打开期间，广播只含协议版本与临时公钥，设备名经加密通道交换后才显示）；**已绑定**（实例名与附加记录只含由绑定时交换的广播密钥按时间窗口派生的轮换令牌，陌生设备无法识别或跟踪） | 同左 | 绑定只记对方公钥与广播密钥，不记 Wi-Fi 名或 IP，换网络照样自动发现；客户端隔离 / 屏蔽组播的网络无法发现，需在子页说明 |
| 已知坑 | 权限被拒时 `NWBrowser` 报 `.waiting` + `PolicyDenied`，但 `NWListener` 仍可能显示 `.ready`，不能用监听状态判断权限 | 服务地址会变，不得持久化 IP；用 `registerServiceInfoCallback` 取最新地址 | 发现层对外只暴露「设备身份 + 可达端点流」，权限状态单独上报 |

### 4.3 同步数据范围（研究分类，S1 / S2 待定）

| 类别 | 数据（现有落点） | 建议 | 理由 |
|---|---|---|---|
| 资讯内容 | 资讯条目、正文块、图片引用（`ListSqlStore` 各命名空间、文章缓存） | 同步 | 用户核心数据；正文与图片按内容哈希去重传输 |
| 用户状态 | 已读、收藏、稍后读、不感兴趣、关注主题与自定义主题 | 同步 | 多端一致的阅读状态是同步的主要价值 |
| 向量 | `vec_rows`（资讯向量） | **条件同步**：仅当双方 Embedding 模型指纹一致 | 见 §4.7 |
| AI 推理结果 | 摘要、速览、分流分组、主题分类、画像、播客脚本 | **同步（S1）**：记录能力、`PROMPT_VERSION`、模型指纹、后端、HLC；本机没有直接采用，两端都有按 HLC 最后写入者胜；同步来的结果与本机结果同等参与命中，不重算 | 省算力；版本差异由元数据识别 |
| 设置 | 开关、选项、AI 能力运行方式、播客个性化 | **不同步（S2）** | 每台设备独立 |
| 密钥材料 | 云端 Key、设备私钥、绑定密钥 | 不同步 | 设备密钥材料 |
| 订阅源 | RSS 订阅源列表 | **同步（S6）** | 抓取刷新各设备自己执行 |
| 设备本地 | 端侧模型文件、OpenCL / Metal 缓存、滚动位置、日志、性能埋点、推理任务队列 | 不同步 | 与设备硬件或进程强相关 |

### 4.4 配对与信任（S3 已定）

- **设备身份**：每台设备首次启用同步时生成长期 Ed25519 密钥对，私钥存 Keychain / Android Keystore；设备 ID = 公钥摘要。
- **首次配对**（设置 TAB → 多端同步子页）：两端打开子页进入配对可见 → 一端选择对方 → 对方弹出请求 → 临时密钥协商建立加密通道 → 两端显示同一组校验码、用户两端确认（S7 已确认）→ 交换长期公钥与广播密钥 → **绑定落盘**（密钥进 Keychain / Keystore，绑定记录进同步分区存储）。
- **之后发现**：已绑定设备在任意局域网内按轮换令牌互相识别并自动建连（§4.2）。
- **之后连接**：双向 TLS 1.3，证书由设备密钥自签，按信任列表固定公钥（pinning）；未配对设备只能看到「有一台 LightSpot 设备」，拿不到任何数据。
- **吊销**：任一端可解除配对，删除对方公钥并停止同步。

### 4.5 传输与同步协议

| 层 | 方案 | 说明 |
|---|---|---|
| 连接 | TCP + TLS 1.3（Apple：Network.framework `NWConnection`；Android：`SSLSocket`；共享层用 Ktor 原始套接字或平台注入） | QUIC 在 Android 侧缺少系统级支持，本期不选 |
| 帧 | 长度前缀 + CBOR（`kotlinx.serialization` 已在工程内） | 便于流式、可扩展字段 |
| 版本协商 | 握手交换协议版本、数据模式版本、能力位 | 低版本端只同步双方都支持的数据类别 |
| 增量同步 | 每端维护「已从各对端收到的最大时钟」（版本向量），握手后互发缺失的变更日志条目 | 断点续传：按批确认 |
| 大对象 | 正文、图片、向量块按内容哈希寻址，先发清单、对方缺哪个再拉哪个 | 去重、可续传 |
| 触发（S4 已定） | **建连后自动触发**：先按版本向量补齐，连接期间本地新变更实时推送（S8 已定，按短时间窗口合并成批） | 同步传输经保活所有者执行（Android 前台服务 / macOS 系统活动），不新增常驻后台服务 |

**冲突模型**：

- 每条实体记录带 `entityId`（稳定、全局唯一，跨设备不变）、`hlc`（混合逻辑时钟：物理时间 + 逻辑计数 + 设备 ID，单调可比）、`deleted`（墓碑）。
- 标量字段（如已读、收藏时间）按字段级「最后写入者胜」（LWW，以 HLC 比较）。
- 集合字段（如收藏标签、主题成员）用「增删集合」（OR-Set）语义，避免一端删、一端加时互相覆盖。
- 墓碑保留期 ≥ 最长离线时间（研究报告给出建议值与清理策略），过期墓碑与对端确认后清理。

### 4.6 本期在代码里落地的「同步就绪」改造（有真实调用方，不写空实现）

| 改造 | 落点 | 本期调用方 |
|---|---|---|
| 实体稳定 ID 规范：资讯以规范化链接哈希为 `entityId`，用户自建实体（自定义主题等）用 UUID | `:shared:data` 各 Store | 现有读写路径（替代散落的 link 字符串键比较） |
| 混合逻辑时钟 `HybridLogicalClock`（值对象）+ `SyncClockStore`（持久化本机时钟） | `:shared:sync` | `ListSqlStore` 写入时填 `hlc`（替代现 `ts` 的语义含混） |
| `ListSqlStore` / `SqliteVectorStore` 表结构增量迁移：增 `entity_id`、`hlc`、`origin_device`、`deleted` 列 | `core/migration` 新步骤 | 现有查询过滤 `deleted = 0`；配置导入导出带上新列 |
| 设备身份：`DeviceIdentityStore`（生成并持久化设备密钥与设备 ID） | `:shared:sync` + 平台密钥注入 | `origin_device` 列写入 |
| 向量指纹：Embedding 模型指纹（模型文件哈希 + 预处理 `PROMPT_VERSION` + 维度）写入 `vec_meta` | `prevec` | 现有「换模型后重算」判定改为按指纹比较 |

以下**只写进 `docs/sync/` 接口草案，不进正式代码**（避免无调用方的空实现）：发现、传输、配对、同步引擎。草案签名（commonMain，命名遵守 ADR-13 后缀表）：

```kotlin
interface PeerDiscoveryEngine {
    val peers: Flow<List<DiscoveredPeer>>          // 设备身份 + 可达端点
    val permission: StateFlow<LocalNetworkPermission>
    suspend fun advertise(self: DeviceIdentity)
    suspend fun stop()
}

interface PeerTransportEngine {
    suspend fun connect(peer: DiscoveredPeer, trust: TrustedPeer): PeerSession
    fun incoming(): Flow<PeerSession>
}

interface PairingCoordinator {
    suspend fun startPairing(method: PairingMethod): PairingChallenge
    suspend fun confirm(challenge: PairingChallenge, input: PairingInput): PairingResult
    suspend fun revoke(peer: TrustedPeer)
}

interface SyncChangeJournalStore {
    suspend fun changesSince(vector: VersionVector, categories: Set<SyncCategory>, limit: Int): ChangeBatch
    suspend fun apply(batch: ChangeBatch): ApplyResult      // 冲突按 §4.5 规则合并
}

interface SyncCoordinator {
    val state: StateFlow<SyncState>
    suspend fun syncWith(peer: TrustedPeer, categories: Set<SyncCategory>): SyncReport
}
```

### 4.7 向量数据同步专项

- **能不能直接用对端的向量**：只在 Embedding 模型指纹完全一致时可以（不同模型、不同量化、不同预处理版本的向量不可比）。指纹不一致时只同步资讯本体，接收端按现有预向量化流程重算。
- **格式**：沿用 `vec_rows.vector` 的二进制 BLOB（float32 / float16，由 `vec_meta` 记录），按批打包并带校验和；接收端写入同一张表，索引按现有路径重建。
- **体量估算**：研究报告给出「每千篇资讯向量体积 × 维度」估算与压缩（float16）收益，并评估是否需要分批与限速。
- **sqlite-vec**：迁到共享层后三端都静态链接同一份 sqlite-vec，`loadExtension` 不可用的问题在自带 SQLite 上消失，向量检索结果三端一致，这也是同步后检索结果可比的前提。

### 4.8 iCloud 的关系（D6）

同步模型（实体 ID、HLC、墓碑、变更日志、类别）与传输解耦：局域网是第一种传输，iCloud（CloudKit）后续作为第二种传输接入同一个 `SyncChangeJournalStore`，不再另起一套数据模型。

---

## 5. 多端架构设计约束文档（R4 · r8 已完成）

> **r8 交付**（用户 2026-10-22「现在就要做」）：
> - 改写 `docs/architecture/constraints.md` 为多端正本：ADR 索引增加「范围」列（共同 / Android / Apple / 同步），保留原 ADR 编号与 §5 章节号（代码注释与规则文件按编号引用）；新增治理规则 7–10、总原则 7–9、§4.5–§4.8（平台能力接口、设计令牌、功能矩阵、互操作边界），§3 / §5–§8 / §13–§15 补多端口径与 Apple 落法；§4.2 写明抽模块按多端计划执行；§10 / §11 Android 细则迁入分册、原处留指向。
> - 新增 `constraints-android.md`（§A1 / §A2 原样迁入 + Android 专属约束索引）、`constraints-apple.md`（M01–M12，每条标注 macOS / iOS 适用性）、`constraints-sync.md`（S0 已拍板决策、S1 同步就绪数据模型、S2 发现、S3 类别、S4 配对、S5 协议、S6 所有者）。
> - 新增 ADR：ADR-23…ADR-28（共同 / 同步）、ADR-M01…ADR-M12（Apple），守卫工具未就绪的一律标「人工评审」并写明评审要点。
> - **r9（2026-10-22）用户修订 M02**：Apple 统一组件有合适的 macOS 系统设计组件时以其为底座封装，保证原生风格；系统没有对应组件时才自绘；与 Android 按功能语义对应、不做视觉复刻。连带修订：M01 改为「系统底座组件沿用系统反馈，自绘组件用令牌」；正本 §4.6 令牌分「共同语义令牌 / 平台令牌」，系统底座组件不强套 Android 数值。
> - `ArchitectureDocGuardTest` 扩展：分册存在且由正本链接；分册同受「引用守卫类 / 规则文件存在、不写死版本号」校验；分册禁止另开 ADR 索引。7 个用例全绿；反向验证（分册注入不存在的守卫名）守卫报红，已还原。
> - 同步更新 `development-defaults.mdc` 第 14 条与 `README.md` 架构约束指引。
>
> 以下为 r7 方案原文，与交付内容一致处不再重复说明；编号以正本索引为准（Apple 分册最终为 M01–M12）。

### 5.1 文档结构

| 文件 | 内容 | 守卫 |
|---|---|---|
| `docs/architecture/constraints.md`（正本，改写） | 治理规则 + **共同约束** ADR 索引（与平台无关的决策）+ 指向分册 | `ArchitectureDocGuardTest`（扩展为校验分册存在、守卫类 / Swift 守卫目标都真实存在） |
| `docs/architecture/constraints-android.md`（新增分册） | Compose / Kyant / 空 Box / blit / Material 禁用映射 / 前台服务 / 1px 保活 / Compose 可跳过性 等 Android 专属约束（从现正本迁出，内容不变） | 现有 Android 守卫全部保留 |
| `docs/architecture/constraints-apple.md`（新增分册） | SwiftUI / 液态玻璃 / Swift 并发 / Scene 与窗口 / 菜单命令 / 本地网络隐私 / 签名分发 等；每条标注「macOS 本期生效」「iOS 同样适用」或「iOS 立项时补」 | SwiftSyntax 守卫 + SwiftLint 自定义规则 + 人工评审 |
| `docs/architecture/constraints-sync.md`（新增分册） | 同步数据模型约束（实体 ID、HLC、墓碑、类别、向量指纹、协议版本） | `:shared:sync` 单测 + 结构守卫 |
| `docs/architecture/agent-process.md` | 不变（流程纪律） | — |

### 5.2 共同约束（三端一致，正本保留）

| 编号 | 决策 | Android 落法 | macOS 落法 |
|---|---|---|---|
| ADR-01（修订） | 分层边界由 **KMP 模块** 依赖方向保证；commonMain 禁平台 import；`:shared:*` 方向 core → data → sync → ai → presentation | Gradle 依赖 + `KotlinAst` 守卫 | Swift 包依赖方向：Features → Design → shared 框架；Design 不依赖 Features |
| ADR-03（扩展） | 不阻塞线程、协程 / 任务挂所有者、取消可传递、调度器注入 | 现有守卫 | Swift 6 严格并发（`complete`）；禁 `DispatchSemaphore.wait` / `DispatchQueue.main.sync` / `Thread.sleep`；`Task` 挂在所有者上（视图 `.task` 修饰符自动取消）；Swift `Task` 取消须传到 Kotlin 挂起函数（P0 验证 Swift Export 的取消桥接） |
| ADR-04（扩展） | 单向数据流：状态持有者只暴露只读状态 | VM `StateFlow` + `collectAsStateWithLifecycle` | 共享状态持有者 → Swift 侧 `@Observable` 只读适配器；视图不持业务可变状态；订阅随视图消失取消 |
| ADR-05（扩展） | 性能有预算、有度量；埋点唯一出口 `PerfTrace`，段名同一套 | `android.os.Trace`；Compose 可跳过性预算 | `OSSignposter`；SwiftUI 视图重算以 Instruments「SwiftUI」模板做基线（人工评审 + 基线脚本） |
| ADR-06 / ADR-18 | Runner 契约、Router 门面、争用档位策略 | 不变，迁入 `:shared:ai` | 同一份代码；Apple 档位映射 CoreML ↔ NPU、Metal ↔ GPU、CPU ↔ CPU |
| ADR-10（扩展） | 一件事一个所有者；所有者在 shared，平台壳只渲染 | 现所有者表 | 同一张表；Swift 侧不得出现第二个导航 / 滚动 / 面板 / 播放所有者 |
| ADR-11 / 12（扩展） | 依赖只在组合根装配 | `AppContainer` → shared 装配图 | Swift 只有一个组合根（App 入口）；视图不得做服务定位 |
| ADR-13（扩展） | 命名后缀表 | 不变 | Swift 类型同表；值类型 `struct` 不受限 |
| ADR-16（扩展） | 视觉 / 动效不为性能降级 | 现分册 | 不得为性能关 `glassEffect`、改纯色、去掉弹簧动画或按压缩放；动效参数来自令牌 |
| ADR-17（扩展） | 文件行数预算只减不增 | 不变 | Swift 文件同样登记预算 |
| ADR-19 | 文案唯一入口 `DisplayCopyGateway` | 不变 | Swift 只用共享层产出的展示文案；禁止 Swift 侧自行格式化业务文案 |
| ADR-20（扩展） | 产品面与 CLI 目录同步 | 不变 | macOS 适配器实现同一目录；菜单命令与 CLI 命令同编号 |
| ADR-22（修订） | 明确不引入的框架 | 维持不引入 Hilt / Koin / Room / Compose Navigation / Haze；**「抽 Gradle 模块」从「独立决策」改为本计划授权范围内执行** | Apple 侧明确不引入：第三方 UI 框架、第三方模糊 / 玻璃库、Combine 新用法（新代码用 Observation + Swift 并发）、第二套依赖注入框架 |
| ADR-23（新增） | 平台能力经接口注入；commonMain / `appleMain` 不得出现单一平台语义（§2.4） | `androidMain` / 注入 | `macosMain` / Swift 注入；iOS 目标 CI 编译校验 |
| ADR-24（新增） | 设计令牌单一来源 | 生成 Kotlin 常量 | 生成 Swift 常量 |
| ADR-25（新增） | 功能对等矩阵 | `CliProductSurface` | 页面注册表 |
| ADR-26（新增） | 同步就绪数据模型（实体 ID / HLC / 墓碑 / 设备来源 / 向量指纹） | 迁移步骤 | 同一份 shared 代码 |
| ADR-27（新增） | Kotlin ↔ Swift 互操作边界：只经 Swift Export 公开 API；Swift 不直调 MNN C API；Swift 不含业务规则 | — | SwiftSyntax 守卫 |

### 5.3 差异约束

**Android 分册（从现正本迁出，内容与守卫不变）**：ADR-14 覆盖态不卸栏目、ADR-15 Overlay / blit / 方案 C / 弹窗宽度、ADR-21 设置卡内行、Material 禁用映射、Compose 可跳过性预算、导航 / 滚动所有者的 Android 细则（SavedStateHandle、`AppShellScrollStore`）、前台服务与 Live Update、1px 保活层、Release 安装带 `.dm`、冷启动脚本口径。

**Apple 分册（新增，本期 macOS 生效）**：

| 编号 | 约束 | 适用 |
|---|---|---|
| ADR-M01 | 液态玻璃只用系统 `glassEffect`；同一区域多个玻璃元素放进同一个 `GlassEffectContainer`，避免嵌套采样；有玻璃的区域禁止改纯色冒充 | macOS / iOS |
| ADR-M02 | 统一组件（r9 修订）：有合适的 macOS 系统设计组件时**以系统组件为底座封装**，风格跟随系统；系统没有对应组件时才自绘；与 Android `ui/unified` 按功能语义对应而非视觉复刻；页面只用封装后的统一组件 | macOS / iOS |
| ADR-M03 | Scene 与窗口：主窗口 `WindowGroup` + 文章可独立窗口；窗口状态不参与导航真相（导航真相在共享状态） | macOS 专属 |
| ADR-M04 | 菜单命令与快捷键：每个菜单项对应 CLI 目录里的一条命令，禁止只存在于菜单的功能 | macOS 专属 |
| ADR-M05 | 后台与节能：长任务只经保活所有者开 `ProcessInfo` activity，结束必须 `endActivity`；禁止常驻 `.userInitiated` | macOS 专属（iOS 对应 `BGContinuedProcessingTask`，见附录 A） |
| ADR-M06 | 滚动位置：与 Android 同口径（进程内记忆、杀进程回默认位置），禁止写 `@SceneStorage` / `UserDefaults` 恢复滚动 | macOS / iOS |
| ADR-M07 | 本地网络隐私：`Info.plist` 声明 `NSLocalNetworkUsageDescription` 与 `NSBonjourServices`；不以监听器状态判断权限 | macOS / iOS |
| ADR-M08 | 签名与分发：Hardened Runtime 必开；DMG 脚本唯一入口；付费账号到位后开启公证与 staple | macOS 专属 |
| ADR-M09 | 密钥与敏感数据：云端 Key、设备私钥只存 Keychain | macOS / iOS |
| ADR-M10 | 内存与模型：大模型加载前按可用内存与热状态判定（策略在共享层）；Metal 资源随引擎卸载释放 | macOS / iOS |

**iOS 分册**：iOS 立项时建立；附录 A 的后台任务、灵动岛、后台无 GPU 等结论届时写入，本期不建空文件。

### 5.4 Swift 侧守卫（对应 ADR-02「看语法结构，不搜字符串」）

- 用 SwiftSyntax 写守卫工具（测试目标内，与 `KotlinAst` 对称），检查 import 方向、禁用 API（`DispatchSemaphore.wait`、`DispatchQueue.main.sync`、业务页直接用未封装的系统控件、有合适系统组件却自绘、Swift 直调 MNN C API）、`#if os(...)` 只出现在允许的适配文件。
- SwiftLint 只用于格式与简单规则，结构性规则一律走 SwiftSyntax。
- `ArchitectureDocGuardTest` 扩展：分册存在、每条 ADR 有守卫或「人工评审」标注、Swift 守卫目标真实存在。

### 5.5 与现正本的冲突点（随本计划授权一并修订）

| 现正本 | 冲突 | 修订 |
|---|---|---|
| ADR-01「抽模块暂缓」 | 本计划必须抽 KMP 模块 | 改为按本计划执行；守卫随模块边界迁移，搬家与守卫更新同一提交 |
| ADR-22「抽 Gradle 模块为独立决策」 | 同上 | 移出「明确不做」，改为本计划授权范围 |
| 大量守卫写死 `app/src/main/java/...` 路径 | 文件搬到 `shared/*` 后失效 | 守卫锚点跟结构走（`unit-test-guard-conventions.mdc`），禁止以删守卫换绿 |

---

## 6. 分阶段实施（本期）

> 估时为单人全职粗估（人周），非承诺。每阶段结束 Android 须可发版、既有守卫全绿、行为零回归。

| 阶段 | 内容 | 人周 |
|---|---|---|
| P0 工具链、骨架与约束正本 | Kotlin 升至 ≥ 2.4.20；`shared/*` KMP 模块（android、macosArm64、iosArm64、iosSimulatorArm64）；Xcode 工程（仅 LightSpotMac）+ 两个跨 Apple Swift 包；`native/` C API 与 Apple 端 MNN 构建（`MNN_METAL=ON`、`MNN_COREML=ON`）；CI（含 iOS 模拟器编译校验）；令牌生成器；功能矩阵守卫空壳；DMG 脚本骨架；约束正本与分册已于 r8 完成，P0 起按正本执行，并建立 Swift 侧 SwiftSyntax 守卫工具、把 Apple 分册「人工评审」条目逐条换成守卫；**技术验证**：① 现有 Main / Embedding MNN 包在 Mac 上 Metal / CoreML / CPU 跑通并记录质量、tokens/s、内存、加载耗时；② MNN-CoreML 对大模型回退 CPU 的算子比例；③ Swift Export 的 Flow / sealed / suspend / 取消桥接；④ 免费账号签名的 macOS App 能否正常使用本地网络、Keychain | 2–3 |
| P1 纯逻辑下沉 `shared:core` | `util/display`、`util/time`、`util/search`、`util/summary`、`data/json|model|parser|feed|search`、`data/tts` 纯逻辑、`core/architecture|concurrent|diagnostics|motion`；日志接口；守卫锚点随迁 | 3–4 |
| P2 平台抽象、数据层与同步就绪 | 平台能力接口；`data/prefs` 改 DataStore KMP；`ListSqlStore` / `SqliteVectorStore` 改 androidx.sqlite KMP 驱动 + 自带 SQLite + sqlite-vec 静态链接；OkHttp → Ktor；其余 data 子包迁移；**§4.6 同步就绪改造**（实体 ID、HLC、墓碑列、设备身份、向量指纹）与覆盖安装迁移验证 | 7–9 |
| P3 AI 编排与端侧推理 | `data/llm` 迁入 `shared:ai`；`mnn_jni.cpp` 拆 C API + JNI 薄包装；Apple cinterop；Apple 后端自动选择（芯片、内存、热状态、低电量、CoreML 探测结果）；争用档位 Apple 映射；保活判定下沉 + macOS `ProcessInfo` 实现；部署后 Metal 预热与 CoreML 探测；设置页 Apple 不显示档位 | 7–9 |
| P4 表现层共享 | VM 拆为共享状态持有者 + Android 薄外壳；导航 typed state 下沉；`CliCatalog` 下沉 | 4–6 |
| P5 Apple 设计系统 | 先逐项盘点 Android 统一组件表，标出每个组件的 macOS 系统底座（按钮、开关、选择器、菜单、搜索、列表 / 表格、表单、工具栏、检查器、弹窗等）或「需自绘」（资讯卡、摘要卡、标签行、分流目录、播客全屏等）；按 ADR-M01 / M02 封装，紧凑 / 常规两档；组件画廊（macOS 运行、iOS 模拟器编译），验收按功能语义与 Android 逐项对照、视觉按 macOS 设计规范评审 | 4–5 |
| P6 macOS 全功能页面 | 资讯（列表、筛选、搜索、AI 语义搜索、摘要三卡、AI 分流分组全部操作、收藏、稍后读、不感兴趣、关注主题、debug 可见功能）、文章页（富文本、图片全屏、视频、HDR / 实况图、翻译、选择复制）、播客（三类生成、全屏播放、片头与 BGM、锁屏 / 控制中心等价的 Now Playing）、AI（18 项能力管理、云端设置、模型 `.zip` 导入部署、推理任务列表与详情、Dock 进度）、设置全部子页、升级与冷启动壳；macOS 专属：`NavigationSplitView` 三栏、菜单命令与快捷键、文章独立窗口、拖放、菜单栏常驻面板与关窗后台运行（A1）、App Sandbox 授权清单（A2）；调试 CLI macOS 适配器 | 12–16 |
| P7 局域网同步研究与原型 | `docs/sync/` 研究报告（§4 全部条目的结论、S1–S5 的对比材料、体量与能耗估算）；Mac ↔ Android 原型：Bonjour / NSD 发现、TLS 连接、二维码或配对码二选一原型、单类别（已读状态）增量同步与一类向量块传输；原型代码放 `tools/sync-prototype/`，不进正式产品路径 | 3–5（可与 P4–P6 并行） |
| P8 性能、能耗与分发 | 冷启动 / 滚动帧时间 / 内存 / tokens/s / 每小时耗电（Instruments Energy Log）基线入 `docs/parity/perf.md`；DMG 打包（付费账号前不公证）；隐私清单 | 2–3 |

**总量级**：约 44–60 人周（含并行重叠）。最长链路 P2 → P3 → P4 → P6。

---

## 7. 风险与规避

| 风险 | 规避 |
|---|---|
| 迁移期间 Android 回归 | 只移动不改逻辑；守卫全绿才合并；覆盖安装实机验收；release 冷启动对比 |
| 源码守卫按路径扫描，搬家后失效 | 锚点跟结构走；搬迁与守卫更新同一提交；禁止删守卫换绿 |
| 「为 iOS 打基础」变成写一堆空实现 | ADR-23：接口 + 注入，不写仅 macOS 有 actual 的 expect；iOS 只做编译校验，不写 iOS 实现 |
| 同步就绪迁移改了现有数据语义 | 新列只增不改；`deleted` 默认 0，现有删除路径改为写墓碑前先有守卫锁行为；覆盖安装验证 |
| Swift Export 仍在 Alpha / Beta | P0 验证；UiState 扁平可穷举；Swift 侧薄适配层隔离生成代码；锁 Kotlin 版本 |
| MNN-CoreML 对大模型支持不确定 | P0 实测；按模型记录探测结果，不行自动排除，保留 Metal / CPU |
| MNN Metal 权重在 CPU 侧加载，大模型加载慢、内存峰值高 | P0 实测；沿用 mmap / 驻留策略；内存不足按策略拒绝加载并提示 |
| Android 17 默认禁止本地网络访问 | §4.2 两条路线交 S5 决策；本期不改 Manifest |
| 同步体量大（正文、图片、向量） | 内容哈希去重、按需拉取、float16 压缩评估、分批确认与限速 |
| 免费账号：DMG 未公证需手动放行 | 安装说明写清放行步骤；付费账号到位后开启公证 |

---

## 8. 与现有规则的关系

- Android 冻结视觉 / 动效 / 边距、Kyant 方案 C、按压形变、弹簧回弹、1px 保活层全部保留。
- Router 门面、18 Runner、争用策略、DCS 唯一入口、Screen 只订 VM、导航单一所有者、data 层禁 `AppContainer` —— 迁入 shared 原样保留，并按 §5 补 Apple 对应条款。
- `app-cli-sync.mdc` 扩展为多端；不改 Manifest `<queries>`；模型下载优先 ModelScope。
- 不改任何应用版本字段；macOS 首个版本号由用户另行指定。Kotlin 等依赖升级属于 P0 范围，随 P0 授权执行。

---

## 9. 下一步（须用户本轮明确授权）

1. 授权进入 P0（约束正本已提前完成，P0 中对应条目改为「按正本执行」）。
2. 全部决策已拍板，无待选项。

---

## 附录 A：iPhone 后台执行调研（iOS 阶段使用，本期不实施）

| 事实 | 对 iOS 设计的约束 |
|---|---|
| `BGContinuedProcessingTask`（iOS 26 起）由用户操作发起，系统用 Live Activity / 灵动岛展示进度并允许取消；iOS 27 未新增后台 Kit，灵动岛横屏也显示（`isDynamicIslandLimitedInWidth`） | 后台推理挂这条；自动预向量化跟随用户主动操作（D8） |
| 自动维护类任务不适合，可能被系统取消；进展少的任务在资源紧张时先被终止 | 持续上报进度、可中断续跑 |
| iPhone 后台不能用 GPU（目前仅 M3+ iPad 支持） | 进后台时 Metal 任务在安全点切 CoreML 神经引擎或 CPU |
| 后台用神经引擎需 Background Inference 授权（`com.apple.developer.background-tasks.continued-processing.inference`） | 依赖付费账号；不可用时 CPU 兜底 |
| 开发者模式安装：免费账号签名 7 天过期、最多 3 个 App | 付费账号到位后改 1 年 |

## 附：调研来源

- Apple：TN3179 *Understanding local network privacy*；`NSLocalNetworkUsageDescription` / `NSBonjourServices` 文档；*How to use multicast networking in your app*；开发者论坛 NWListener 权限检测帖；*Performing long-running tasks on iOS and iPadOS*；Background Inference 授权文档；*Energy Efficiency Guide for Mac Apps*（App Nap、`ProcessInfo.beginActivity`）；WWDC25 *Finish tasks in the background*；WWDC26 *Live Activities essentials*
- Android：*Local network permission*（Android 16 可选、Android 17 / targetSdk 37 强制，`ACCESS_LOCAL_NETWORK`）；`NsdManager` 与 `DiscoveryRequest`（`FLAG_SHOW_PICKER` / `FLAG_USER_APPROVED_ONLY`）
- MNN：主库编译文档（`MNN_METAL` / `MNN_COREML`）；模型转换工具文档（MNNConvert 仅支持 MNN→MNN / JSON）；`llmexport` 文档；issue #3322；官方 iOS 示例 MNNLLMChat
- Core AI（已撤销，保留为决策依据）：Core AI 官网、`apple/coreai-models`、WWDC26 *Dive into Core AI model authoring and optimization*
- Kotlin：*What's new in Kotlin 2.4.0 / 2.4.20 / 2.5.0-Beta2*；*Interoperability with Swift using Swift export*
- 代码：`data/prefs/sql/ListSqlStore.kt`、`data/llm/prevec/SqliteVectorStore.kt`、`LightSpotApp.addKeepAliveOverlayIfNeeded`、`docs/architecture/constraints.md`

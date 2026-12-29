---
surface: android-native
req-deliver-change: v14807-data-upgrade-podcast-experience
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

动机与行为范围见 `proposal.md` 和本 change 的七份 delta spec。

当前有四个彼此交叉的结构问题：

1. `UpgradeMigrationManager` 以应用版本变化触发固定历史清单，进度写死，失败仍可能推进版本。
2. `AppContainer.init`、读时迁移、Worker、HomeViewModel 和首页首帧并发访问持久化数据。
3. `PodcastPlaybackController` 把 transport 与 position 混在一个 StateFlow，列表为降重组又丢弃 position，导致 UI 不更新。
4. `PodcastPlaybackService` 只有一条主音轨；14807+ 动态 BGM需要第二音轨，但必须仍表现为同一个媒体会话。

平台与项目约束：

- Android 12+ 系统 SplashScreen 存在，但用户只应感知连续的 LightSpot 品牌启动页。
- 所有登记的升级、刷新和清理完成前不得进入首页。
- 新安装不扫历史空库。
- BGM只作用于14807+ 新生成且明确标记为系统 TTS 的播客；旧播客不迁移。
- 播客实时进度不得让整张列表周期性重组。
- 不新增网络下载或云端素材；音频资产本机原创生成。
- 不降级液态玻璃、UnifiedSlider、按压形变或正常动效。

## Goals / Non-Goals

**Goals:**

- 建立可持续追加的应用版本→存储差异登记和执行协议。
- 将启动初始化拆成“构造核心存储 → 显示应用启动壳 → 运行阻塞迁移 → 创建首页 → 启动后台运行时”。
- 让迁移进度基于本次计划与实际处理数量，而非历史固定百分比。
- 让后台播放服务成为播放位置、记忆、切歌和动态 BGM 的单一事实源。
- 在不增加列表负载的前提下修复卡片、全页面、字幕和切歌进度。
- 为三类系统 TTS 新播客提供原创片头和动态 BGM。

**Non-Goals:**

- 不给14807以前的播客补片头、BGM或来源字段。
- 不给云端 TTS/双人云播客叠加本地 BGM。
- 不把 BGM 烘焙进 M4A。
- 不支持破坏性清理后的旧版本降级读取。
- 不重构播客文章页的 `LazyListState`、列表滚动体系或其它媒体功能。
- 不复制或下载行业节目音频。
- 不修改 CONFIG_VERSION；新增导入字段保持可选。

## Decisions

### 1. 全量替换为单一版本迁移引擎

新增 `core/migration/`：

```text
MigrationReleaseManifest
  └─ 每个 versionCode：changes[] 或 noStorageChanges=true

MigrationRegistry
  └─ 汇总并按 introducedIn + dependsOn 排序

MigrationStep
  ├─ inspect(context): Inspection
  ├─ estimate(inspection): WorkPlan
  ├─ execute(checkpoint, reporter)
  ├─ validate()
  └─ cleanup(reporter)

MigrationVersionStore
  ├─ lastAppliedVersionCode
  ├─ completedStepIds
  ├─ activeStep/checkpoint/attempt
  └─ lastFailure

VersionAwareMigrationEngine
  └─ plan → run → validate → cleanup → commit
```

最终构建删除 `UpgradeMigrationManager` 及固定 `10/50/.../90` 历史编排，不保留兼容 façade。冷启动 UI 直接观察 `VersionAwareMigrationEngine.state`。

旧迁移中已经验证的数据转换算法可以提取为无启动副作用的纯函数，由新 step 调用；旧版本门控、旧进度、旧调度、旧完成标记写入入口不得继续存活。

为什么彻底替换而不是继续给现有 manager 加 if或加薄壳：

- 无法证明跨多个版本顺序。
- 步骤状态与全局版本仍会耦合。
- 新存储继续加入时必然再次散落。
- 双编排在14807切换期会造成同一数据被旧入口和新引擎同时修改。

### 2. 版本窗口和存储格式版本是两层门禁

任务入选：

```text
candidate =
  fromVersion < step.introducedIn <= targetVersion
  OR step未完成
  OR inspect发现遗留源

run = candidate AND inspect.requiresWork
```

应用 `versionCode` 决定“哪些迁移定义可能适用”；各存储自己的格式号、指纹、行数和遗留文件决定“当前设备是否真的执行”。禁止把二者合并成一个 bool。

版本历史边界：

- `fromVersion < 14807`：只进入一次 `LegacyBaseline14807`，由 storage catalog的数据探针判断真实遗留状态；不得构造14804～14806的伪逐版manifest。
- `fromVersion >= 14807`：按 release manifest 合并 `(fromVersion, targetVersion]` 内所有版本声明。
- 未来跨多个版本：先按manifest有序合并，再由每步inspect跳过已经达到目标格式的存储。

每个未来版本必须在 `MigrationReleaseManifest` 中登记：

- 有变化：列出 step ID 和 affected stores。
- 无变化：`noStorageChanges=true`。

JVM 守卫验证 manifest 从14807起连续、最新版本等于 `BuildConfig.VERSION_CODE`、step ID唯一、依赖无环、不能同时声明 changes 与 noChanges。

### 3. 14807 遗留兼容桥只按数据事实执行

14807 首次启动先执行 `MigrationStateBootstrap`，且必须发生在任何旧 `last_version_code` 写入或旧迁移入口运行之前：

```text
读取 app_version.last_version_code
读取 upgrade_migration.last_version_code
读取新 migration_state
检查完整 storage catalog 是否存在遗留数据
        │
        ├─ 三者均空且 catalog空 → FreshInstall(14807)
        ├─ 新状态存在 → Resume/NormalUpgrade
        └─ 其余任意组合 → LegacyBaseline14807
```

Bootstrap同步写入 `originVersion`、`bootstrapSource`、`targetVersion`；`commit()` 返回false视为失败，不得继续执行或放行首页。

14807 注册以下兼容步骤：

- 旧 Room `lightspot.db` → 译文分片。
- MNN cacheDir → filesDir（删除 AppContainer 重复实现）。
- 旧 Feed preferences / 译文整包 → 文件/分片。
- 正文块、日程卡、SVG 三类批迁移，改为可 await 到完成。
- DCS formatter/schema 迁移。
- 向量 normalize / packed 有效性检查与必要重建。
- 不感兴趣向量复制。
- OnDevice LLM DataStore 历史版本链。
- Podcast settings / Inference history 等散落启动迁移。
- 已废弃目录、旧版本键和中间断点清理。

从14806到14807时，DCS formatter v2、有效 packed 和已完成 Worker应被 inspect 跳过，不产生整库写。

历史兼容不只按应用版本抽样；测试资源建立稳定的 `legacy-fixtures/` 矩阵：

| 存储形态 | 必备夹具 |
|---|---|
| Room | 仅旧库、旧库+部分目标分片、已完成目标但旧库残留 |
| DataStore | 旧键链、缺版本键、部分键已迁移、损坏状态快照 |
| JSON/分片 | 仅整包、整包+部分分片、分片完整但旧整包残留 |
| 向量SQLite/packed | 有效匹配、维度/行数/快照不一致、normalize中断 |
| DCS sidecar | formatter旧、schema旧、指纹脏、全部有效no-op |
| MNN目录 | 仅cacheDir、目标已存在、复制中断、同名冲突 |
| MigrationWorker | 未开始、批次中断、目标完成但旧schedule标记残留 |
| 部分备份恢复 | 版本状态缺失但任一上述存储存在 |

每个夹具同时覆盖目标已存在、状态缺失和适用的清理kill-point；catalog完整性测试必须由独立夹具清单驱动，禁止用manifest自己证明manifest完整。

### 4. 完成状态使用同步持久化，失败不推进

中央状态放在独立 `migration_state` SharedPreferences，早期启动可用，关键标记使用同步 `commit()`，避免进程在 `apply()` 未落盘前被杀。

中央状态不是单个无校验键集合，而是双代快照：

```text
slot_a / slot_b
  stateSchemaVersion
  generation
  manifestFingerprint
  stepSchemaVersions
  payload
  payloadChecksum
activeSlot
```

- 写入非active slot并同步提交；回读校验成功后再切active slot。
- 启动先读active，再回退上一代；两代都无效则进入 `STATE_REBUILD_REQUIRED`。
- 重建只允许根据完整storage catalog做只读inspect；所有目标重新验证前禁止进入cleanup。
- manifest/step schema不兼容时必须走显式checkpoint升级器；没有升级器即fail closed，禁止猜游标。
- 状态损坏、回退代次和重建结果写结构化诊断，但不记录用户正文或配置内容。

每一步先完成：

1. 写 active step + checkpoint。
2. 按原子批次处理。
3. 验证目标。

全部步骤目标验证成功后进入统一清理屏障：

1. 预估隔离/数据库事务所需空间并校验可用空间。
2. 持久化 `CLEANUP_PREPARED`、cleanup cursor、源指纹和目标验证摘要。
3. 可移动旧文件先原子 rename 到同文件系统隔离区；数据库表/字段在各自事务或可恢复边界内清理；每项完成同步写 `CLEANUP_ITEM_DONE`。
4. 所有破坏性动作完成后复验目标与清理游标，写 `CLEANUP_VALIDATED`。
5. 同步提交 completed steps、全局 `lastAppliedVersionCode` 与 `TERMINAL_COMMITTED`。
6. 终态提交成功后才把隔离区视为可回收垃圾；删除失败只留下待GC标记，不回退或重跑迁移。

全局 `lastAppliedVersionCode` 只在全部步骤成功后写。

多存储无法共享事务，因此采用“可重入步骤 + 批次checkpoint + 全局验证屏障 + 清理游标 + 延后删源”，不伪装成全局SQL事务。发布后不支持旧APK读取；若线上发现问题，只能发兼容当前数据版本的forward-fix包。

恢复规则：

- 在 `CLEANUP_PREPARED/ITEM_DONE` 中断：根据cursor和隔离区继续未完成清理，不重放已完成破坏性动作。
- 在 `CLEANUP_VALIDATED` 后、终态提交前中断：保留隔离区，重新复验后只重试终态提交。
- 在 `TERMINAL_COMMITTED` 后中断：迁移已完成，只重试隔离区GC。

迁移执行采用 single-flight：

- `VersionAwareMigrationEngine` 为进程级单例。
- 进程内 `Mutex` 保证同一时刻只有一个执行者；重复调用join同一 `Deferred<Result>`。
- 每次启动写入唯一 `runId`；所有checkpoint、heartbeat和commit携带该编号。
- 进程恢复创建新 `runId` 接管持久化checkpoint；旧编号迟到回调不得写状态。
- Activity旋转、重复 `onCreate`、前后台切换只重新观察state，不重新启动第二份迁移。
- 共享执行运行在进程级 `SupervisorJob`，观察方取消只停止 await，不取消迁移本体。
- 共享运行绑定 `targetVersion + manifestFingerprint`；覆盖安装后指纹变化必须重新规划兼容窗口或显式拒绝旧checkpoint，禁止不同target并发。
- 每个step在原子批次边界检查 `runId` writer lease 与取消请求；释放写入权时必须持久化 `writerStopped(runId, checkpoint)`。
- heartbeat超时只产生“疑似停滞”。引擎先请求旧step停止并等待其确认退出；确认后才允许自动重试。
- 若旧step、native调用或文件操作在声明的停止等待期内未确认退出，引擎写入 `WRITER_UNCERTAIN` 并 fail closed：不启动第二执行者，启动页只允许安全退出/重启。
- `runId` 不只隔离状态回调；所有实际数据库/文件批次在写前也必须验证writer lease，旧编号失去lease后不得开始下一批写入。

失败分类统一为：

| 类型 | 例子 | 自动重试 | 用户动作 |
|---|---|---|---|
| `RECOVERABLE` | 临时文件锁、一次性IO中断 | 首次仅1次 | 再失败可重试/退出 |
| `PERMANENT` | 不兼容状态schema、无法验证的目标损坏 | 否 | 查看原因并安全退出 |
| `STALL` | heartbeat超时 | 旧writer确认停止后自动1次 | 可安全停止则自动重试；不确定则退出/重启 |
| `INSUFFICIENT_SPACE` | 预检或写入空间不足 | 否 | 释放空间后手动重试/退出 |

空间预检发生在任何源数据变更之前，预算包含目标副本、同盘隔离区、SQLite WAL/DataStore临时文件和安全余量。错误分类与用户文案由一处policy产生，DatabaseUpgradeScreen不得自行猜类型。

### 5. 进度表达完成量，不伪装剩余时间

状态：

```text
Idle
Planning(checkedSteps, totalSteps, label)
Running(stepId, label, completedUnits, totalUnits, overallPercent)
Validating(...)
Cleaning(...)
Succeeded
Failed(stepId, attempt, recoverable, message)
```

Planning 阶段展示“正在检查 X/Y”，总体保持0%。计划冻结后：

```text
percent = floor(completedDeclaredUnits / totalDeclaredUnits * 99)
100 = 所有校验、清理、步骤标记和全局版本 commit 完成
```

工作单位是可核对的完成量，不是 ETA：

- 记录/链接：1 条=1 unit。
- 文件复制：固定块大小=1 unit。
- 固定键迁移：1 step=1 unit。
- 校验、清理和 commit 在 step 中声明独立 unit。

总量只允许扩容；扩容时用已显示百分比作为地板，进度不回退。

每步须在长操作中发送 heartbeat。stall 判定使用该步骤声明的批次时限，不用一个全局短超时误杀大库。

### 6. 冷启动依赖拆为三层、流程拆为五段

依赖层禁止成环：

```text
BootstrapStores
  Context / MigrationVersionStore / 裸SQLite与文件句柄
  禁止launch、collect Flow、打开业务VM、触发读时迁移
        │
        ▼
MigrationDependencies
  仅供inspect/execute/validate/cleanup使用的存储接口
        │
        ▼ StartupGate.Ready
DeferredRuntime
  HomeViewModel / Feed刷新 / packed hydrate / MNN / Workers / 业务Service
```

```text
Application.onCreate
  └─ AppContainer.initBootstrapStores()
       只构造BootstrapStores与MigrationDependencies

MainActivity.onCreate
  ├─ 安装系统 Splash（品牌视觉与应用启动壳一致）
  └─ setContent
       └─ 若有升级任务：DatabaseUpgradeScreen 首帧；否则保持系统 Splash 直到首页首帧
            ├─ 通知系统 Splash 退出
            ├─ orchestrator.run()
            ├─ 成功：创建 HomeViewModel + LightSpotApp
            └─ 失败：重试/安全退出

首页首帧后
  └─ AppContainer.startDeferredRuntime()
       Feed refresh / packed hydrate / MNN runtime / Workers
```

`AppContainer`、Store构造器和Factory在Bootstrap层不得启动协程、collect Flow、打开业务数据库后顺带迁移或写版本。`PodcastPlaybackService` 若在首页前被系统恢复，只能连接BootstrapStores并等待同一StartupGate；不得旁路启动DeferredRuntime。

三层不是同一object里的三个约定方法，而是显式接口：

- `BootstrapStores` 只暴露Context、MigrationVersionStore、storage catalog与裸存储句柄。
- `MigrationDependencies` 仅依赖Bootstrap接口，包级依赖测试禁止import DeferredRuntime类型。
- `DeferredRuntime` 构造需要不可伪造的 `StartupReadyToken`；Ready前访问直接失败并记录调用点。
- `app_version.last_version_code` 的启动即写路径必须在bootstrap接管前删除；旧键只读，终态提交后统一清理。

`HomeViewModel` 不再在应用启动壳分支求值。`composeAppContent` 改为由 `StartupGate.Ready` 决定，不再独立一帧就放行。

系统 Splash 的 keep condition 只读轻量布尔值，不执行 IO。它只保留到应用启动壳首帧，数据库等待全部发生在应用启动壳。

启动所有权按全进程盘点，不只拆 `AppContainer`：

| 入口 | StartupGate.Ready 前 | Ready 后 |
|---|---|---|
| `LightSpotApp.onCreate` | 仅初始化BootstrapStores、迁移状态、日志最小底座 | CacheCleaner、ArticleAutoCache、TTS survey、运行时恢复 |
| `AppContainer` | 构造无副作用依赖，不launch/collect/写旧版本键 | Feed预热、MNN、packed hydrate、业务协调器 |
| `MainActivity` | 系统Splash、仅在有升级时 DatabaseUpgradeScreen、迁移观察 | 创建HomeViewModel与首页树 |
| Process/Activity lifecycle | 只更新无副作用的前台状态快照 | 执行业务resume/pause/onStop调度 |
| Scheduler/Worker | 注册可存在，实际执行等待Gate | 正常调度 |
| `PodcastPlaybackService`早恢复 | 连接BootstrapStores并等待Gate，不读写业务存储 | 创建PlaybackEngine并恢复会话 |

新增 `StartupOwnershipAuditTest` 全仓锁定 Application、生命周期回调、Scheduler/Worker、Service和AppContainer的启动调用；任何新冷启动副作用都必须显式声明所属层。

### 7. 普通冷启动视觉仅一张品牌画面

普通启动画面复用当前应用图标和主题背景，不新增玻璃采样源、Dialog 或首页 Provider。系统层与应用层保持：

- 同一背景色/深浅色映射。
- 同一图标视觉中心和尺寸基准。
- 系统退出动画与应用壳首帧连续。
- 无升级时应用壳只显示主题背景与固定品牌图标；不显示文字、百分比、Spinner或第二次Logo入场。
- 下一次明显视觉变化直接是首页揭示；核心初始化就绪即进入首页，不固定延时。
- 若系统Splash退出前已Ready，可由系统层直接接首页，不为强制展示应用壳增加一帧等待。

数据库升级/失败画面沿用同一壳，但不在本次视觉预览范围；按文字规格实现。

升级/失败壳不使用卡片：

```text
┌──────────────────────────┐
│                          │
│          品牌图标         │
│          当前阶段         │
│       已处理 X / 总量 Y    │  垂直居中簇
│  ━━━━━━━━━━━━━━━  42%    │  图标紧挨进度
│          说明/错误         │
│     [退出]      [重试]     │  按钮紧挨进度
│                          │
└──────────────────────────┘
```

- 正常升级不显示按钮；失败后重试是主操作、退出是次操作，均使用Unified按钮。
- 窄屏/200%字体时动作区用FlowRow换行，整组过长可滚动；按钮保持可达。
- 横屏保持品牌→状态→动作层级，整组仍垂直居中，缩短图标与进度、进度与按钮的间隔，但不改数据状态。
- 禁止居中卡、Dialog、Panel、Backdrop、装饰粒子、渐变光球或Logo呼吸动画。

启动壳适配矩阵：

- TalkBack：焦点顺序为品牌→阶段→处理量/百分比→说明→动作；只在阶段变化自动公告，百分比不主动播报；用户聚焦横向进度条时可读当前值。
- 失败态：进入后焦点移到错误摘要；重试/退出使用Unified按钮、明确语义和至少48dp触控区。
- 200%字体：阶段、数量、错误和按钮允许换行/必要时滚动，不截断、不重叠。
- 横竖屏：只重排视觉，继续观察同一runId；阶段、百分比、重试次数、失败分类和按钮状态不重置。
- 深浅色：系统Splash与应用壳各自使用同主题背景/图标映射，逐主题截图叠加验收。
- 减少动态效果：移除非必要位移/缩放，保留状态层级、静态进度和可读过渡；不得用截图拉伸或延长freeze遮盖闪烁（mem-105）。

### 8. 升级期间禁止冲突任务抢跑

以下从 `AppContainer.init` 异步 launch 中移出：

- Room导入。
- Podcast settings 迁移。
- Inference history 迁移。
- MNN cache 迁移。
- Feed冷启动预热中会写存储的部分。

它们成为 registry step 或在 `startDeferredRuntime()` 中于迁移成功后启动。packed hydrate、三个 MigrationWorker和 HomeViewModel Factory同样受 StartupGate。

### 9. 播客状态拆成低频 transport 与单条高频 progress

```text
PodcastPlaybackTransportState
  currentPodcastId / isPlaying / isBuffering / speed /
  duration / countdown / mediaTransition

PodcastCurrentProgressState
  podcastId / positionMs / durationMs / revision
```

- `PodcastPlaybackStateStore` 是App进程级稳定对象，在BootstrapStores阶段以Idle初值创建。
- Store内部写接口只注入 `PodcastPlaybackEngine`；UI、MainActivity、Pager、卡片和Controller只拿只读Flow。
- Service未创建时Store保持Idle；Service创建/重建后从mainPlayer当前MediaItem、position、duration和持久化队列原子恢复。
- Controller断连不清Store，不用默认0覆盖Service最后确认状态；重连只恢复命令通道。
- 该Store不作为第二个持久化数据库；进程死亡后由Service重建，不保存400ms tick。
- 根级 MainActivity、Pager和列表只订阅低频 transport。
- 当前卡片内部和全页面直接订阅 `currentProgress`.
- 非当前卡片不订阅 progress，显示0。
- 400ms position tick 只更新 currentProgress。
- seek、READY、pause、transition 立即更新 progress。
- `duration == TIME_UNSET` 以 unknown 表达；UI临时回退条目时长，READY后切换真实时长。

高频订阅边界用重组计数锁定：MainActivity根、Home Tab Pager、不可见Tab、播客列表容器、非当前卡片和全页面壳在连续progress tick期间计数不得增长；仅当前卡片/全页面的进度条、时间标签和字幕高亮最小子树可更新。

这沿用 mem-035 的“只更新变化对象”原则，但只维护一个 current progress flow，避免 N 个 card flow。

### 10. 全量替换为 Service 内唯一播放引擎

把位置持久化和切歌规则从 MainActivity 收进播放域：

```text
PodcastPlaybackService
  └─ PodcastPlaybackEngine
       ├─ mainPlayer（MediaSession）
       ├─ BgmCoordinator
       ├─ queue metadata
       ├─ progress memory setting
       └─ PodcastDataStore persistence

PodcastPlaybackController
  └─ 无状态 MediaController command client + PlaybackStateStore只读适配
```

队列 MediaItem metadata 携带 podcastId、resumePosition、type、音频来源、生成版本、narrationStartMs。服务在任何媒体切换中先原子解析新条目起点，再发布新 ID + position + duration，避免先0后跳。

通知栏、锁屏、耳机 next/previous和自动续播都由同一服务监听链处理。MainActivity删除重复的暂停/停止写位置逻辑。

最终构建不保留旧 Controller 内的 position轮询、自动续播状态机、记忆持久化和切歌编排；这些全部迁入 `PodcastPlaybackEngine`。Controller只发送用户命令并暴露PlaybackStateStore只读流，不从MediaController事件另建transport/progress事实。

`PodcastPlaybackEngine` 内使用单消费者 command actor：

```text
UI / 字幕 / 自动续播 / 通知栏 / 锁屏 / 耳机
                    │
                    ▼
          PodcastPlaybackCommandQueue
                    │ 单消费者
                    ▼
 transitionId++ → 保存旧曲 → 解析新曲起点 → prepare/seek
                    │
                    ▼
             原子发布新状态
```

- 每条命令携带 `commandId`；每次媒体切换携带 `transitionId + podcastId + mediaItemId`。
- next→previous→seek 等快速混合命令严格串行；可合并的连续seek只保留最后目标，不可合并的切歌不得乱序。
- 持久化、prepare、seek、BGM切换和transport/progress发布属于同一transition。
- 旧transition的Player回调、异步DataStore结果和淡化协程在写状态前校验revision；失效即丢弃。
- 系统next/previous不得让裸Player先公开切到新曲0ms。MediaSession通过命令门控/ForwardingPlayer把系统transport送入同一actor，在保存旧位置并解析resume后才完成切换。
- 删除队列项、Service重建和Controller重连也进入该actor，禁止旁路直接操作mainPlayer。

“进度记忆”由服务持续观察：

- enabled：离开旧曲前保存；进入新曲时恢复。
- disabled：任何路径都不写，包含自然完成；旧记忆保留但不读取，新曲始终从0开始。
- 切换开关不强制当前播放跳回0，只影响下一次持久化和下一次载入，避免在听过程中突然跳转。
- 新增独立 `PodcastPlaybackPositionStore`，只保存稳定podcastId、position、updatedAt和完成标记；禁止调用 `PodcastDataStore.updatePlaybackPosition()` 重写整份entries JSON。
- 写入触发点为暂停、切歌、停止、自然完成、Service安全销毁和有界周期checkpoint；400ms UI ticker只写内存Store。
- 删除播客时通过同一command actor删除位置记录；save/delete/update以podcastId串行，避免删除后迟到写复活位置。
- `PlaybackPositionCheckpointIntervalMs = 15_000L`，因此系统强杀时最多丢失15秒进度；暂停、切歌、停止和完成仍立即保存。

### 11. seek 是单一命令，不叠加 play/pause

新增挂起式/排队式 `seekAndMaybePlay`：

- Controller未连接：保存最后一个待执行 seek。
- 已连接：一次设置 media、prepare、seek和期望播放态。
- UI不再在 `onSeek` 后根据旧 `isPlaying` 再调用一次主播放键。
- 乐观字幕锚点只有收到真实 progress revision后才确认；失败则恢复真实位置并显示可诊断状态。

`connectRequested` 在连接失败时复位，允许重试。

### 12. 14807+ 新播客写明确音频 provenance

`PodcastEntry` 新增可空字段：

```text
scriptOrigin:
  ON_DEVICE_LLM
  CLOUD_LLM

synthesisOrigin:
  ANDROID_SYSTEM_TTS_ON_DEVICE
  VOLC_CLOUD_SINGLE
  VOLC_CLOUD_DUAL

generatedByVersionCode
introAssetVersion
narrationStartMs
```

旧 JSON 缺字段为 null，直接判为无动态 BGM；不扫描、不写回历史条目。

动态BGM唯一资格真值表：

| 生成版本 | 脚本来源 | 语音合成来源 | narrationStartMs | BGM |
|---|---|---|---|---|
| `<14807`/null | 任意 | 任意 | 任意 | 否 |
| `>=14807` | 端侧LLM | 本机Android系统TTS | 有效 | 是 |
| `>=14807` | 云端LLM | 本机Android系统TTS | 有效 | 是 |
| `>=14807` | 任意 | 火山单人/双人云合成 | 任意 | 否 |
| `>=14807` | 任意/null | null/未知 | 任意 | 否 |
| `>=14807` | 任意 | 本机Android系统TTS | null/无效 | 否并记录生成缺陷 |

脚本来源只用于可追溯，不参与BGM开关；资格只看语音合成来源、生成版本和正文起点。

### 13. 分类片头在生成期写入，BGM在播放期叠加

`PodcastIntroBed` 按 PodcastType 选三类 intro raw，并返回实际 `narrationStartMs`。片头仍写进 M4A，确保离线单文件包含品牌开场。

BGM不写进 M4A，原因：

- 用户改比例须实时生效。
- 后续换资产须影响既有14807+播客。
- 不修改 round PCM字节和字幕时间轴。

### 14. 动态 BGM由 Service内从播放器统一管理

`PodcastPlaybackService` 内新增一个不申请音频焦点、不创建 MediaSession的 BGM ExoPlayer：

- mainPlayer：`handleAudioFocus=true`，唯一系统媒体会话。
- bgmPlayer：`handleAudioFocus=false`，repeat one，content type music。
- BGM有效音量=`mainPlayer.volume × ratio`。系统媒体音量在 AudioFlinger之后同时作用两轨。
- 不加入会压低人声的运行时limiter或ducking；人声player volume保持100%。
- 主 player 的 play/pause/stop、焦点与 route 事件驱动 BGM。
- Service销毁释放两者。
- BGM失败只停伴奏，主音频继续。

为什么不使用 SoundPool/MediaPlayer：

- 生命周期、焦点和路由难与 Media3统一。

为什么不烘焙：

- 不满足实时设置与未来资源替换。

为什么不做自定义 PCM AudioProcessor：

- 它能做样本级混音，但会把资源解码、循环、seek和实时轨道管理塞进主解码链，风险与维护成本高于同 Service 双Player；本版本先用统一 Service时钟和事件同步。

### 15. BGM时间轴规则

- `position < narrationStartMs`：BGM停止并归零。
- 进入正文：BGM位置=`(position - narrationStartMs) % bgmDuration`。
- 用户 seek或切歌：重新按上述公式定位一次，并记录新的BGM墙钟锚点。
- 暂停/恢复：保留 BGM位置。
- 语音倍速变化：BGM保持1.0x。
- 正常播放中BGM只按 `elapsedRealtime` 增量前进，不以主播客媒体position作为漂移目标；0.5x/2x下主播客媒体时钟与BGM墙钟自然分离，不触发校正。
- 切歌：BGM随 main volume监听共享现有淡出/淡入；新曲按其正文位置重新定位。
- 同类型切歌也重定位，避免把上一集相位误当新集状态。

Service只在用户seek、媒体切换和片头边界做硬同步。播放中仅用BGM自身player position与墙钟锚点检查其是否异常停滞；不得拿加速后的主播客position持续校正BGM。

用户已接受的恢复边界：播放Service被系统回收后重建时，不恢复旧BGM相位；若当前主音频位于正文且资格字段完整，当前类型BGM从0开始，主音频不得等待。该行为可能使恢复前后音乐相位不连续，但避免新增BGM相位持久化；须在QA和UPGRADE限制中写明。

### 16. BGM设置和预览

`PodcastSettingsDataStore` 新增整数百分比：

- range 0..30
- fallback 15
- 写入时 clamp

新增 `PodcastBgmVolumeSettingCard` 到 business 层，复用 `UnifiedCardRow + UnifiedIntSlider + UnifiedSliderPreviewValue`。

- 拖动：UI更新 preview，并以合并后的最新值最多每帧一次发给 Controller。
- 松手：一次写 DataStore。
- Service观察已提交值；preview通过单一自定义会话命令覆盖临时比例。
- 离开页面/取消拖动：回到最后提交值。
- 配置导入写入 DataStore后同样由 Service观察并平滑更新。
- 每次进入拖动生成唯一 `previewOwnerToken`，命令携带递增revision与开始时committed base。
- 旋转、返回、取消和Composable销毁发送owner失效；若命令通道已断，Service在owner租约过期或重连时回到最新committed值。
- 配置导入或用户完成新提交会提升committed revision；旧owner/旧revision迟到不得覆盖它。
- Service重建不恢复临时preview，只从DataStore读取最新已提交比例。

### 17. 原创音频资产可复现

新增本地脚本 `scripts/generate-podcast-audio-assets.py`，仅用 Python标准库生成 PCM WAV：

- DAILY：短促、清晰、低密度节奏提示。
- ARTICLE：温暖、克制、稀疏叙事铺底。
- TOPIC：现代、轻流动、探索感。

输出：

- 三类 intro。
- 三类无缝循环 BGM。
- `docs/podcast-audio-assets.md`：生成参数、用途、版本、SHA-256、原创声明和行业参考来源。

BGM源峰值保留足够余量，30%上限下不与100%人声争抢。资产文档记录peak/RMS；以代表性系统TTS样本做30%离线叠加，要求零削波样本且true peak≤-1 dBTP，失败只能降低并重生成BGM资产，不得压低人声或加运行时limiter。交付前对三类执行：

- 波形边界/循环接缝测试。
- 手机扬声器试听。
- 耳机试听。
- 长循环疲劳试听。

### 18. 14807 的播客存储声明

`podcast_data`：

- 新增可空 provenance/narration字段。
- 旧条目不写回，保持无 BGM。

`podcast_settings`：

- 新增 BGM percent；缺键读取15。
- 不需要全库写默认值。

`config import/export`：

- 新增可空字段；缺失保持本机值；CONFIG_VERSION不变。

这些变化登记在14807 release manifest。因为无需改历史播客，inspect返回“无需批量迁移”，不会制造升级进度。

### 19. 测试分层

JVM纯逻辑：

- 版本窗口、依赖拓扑、无变化声明、无差异跳过。
- 进度单调、扩容不回退、100%提交门禁。
- 失败注入、checkpoint、清理顺序、版本不推进。
- progress state拆分与只有当前条目更新。
- memory enabled/disabled transition。
- BGM eligibility、intro边界、seek modulo、倍速、crossfade volume。
- 音量 clamp和配置兼容。

Robolectric / 本地 Android单元：

- SharedPreferences同步状态。
- DataStore可选字段。
- raw音频解析、时长、循环首尾、峰值。
- Service/Controller命令和连接失败重试（不使用 connected tests）。

源码守卫：

- MainActivity不再挂升级 `UnifiedProgressDialog`。
- 首页创建受 StartupGate。
- PodcastScreen根不订阅 `currentPositionMs`。
- 设置卡使用 Unified组件。
- manifest每版声明。

真机：

- 相邻升级、同版本补迁、失败重试。
- 普通冷启动品牌连续性。
- 播放/暂停/字幕/手动自动和系统切歌。
- 滑动大播客列表时当前进度持续且不卡。
- 三类片头/BGM、实时音量、耳机/后台/锁屏。
- 三类音频扬声器/耳机/长循环试听。

所有 Gradle测试和构建串行，禁止 connectedAndroidTest。

严格性能预算以同一真机、同一数据集/播客、同一电源与温控状态、同一滑动/播放脚本的改前基线对比：

- 播客列表卡顿率增量≤1个百分点。
- progress tick期间MainActivity、Pager、非当前Tab、列表容器和非当前卡片重组数=0。
- 开启BGM相对单主音轨CPU增量≤3个百分点。
- 开启BGM相对单主音轨PSS增量≤16MB。
- 连续30分钟双音轨播放audio underrun=0，结束/切歌/Service销毁后BGM player资源释放。

任一超限即阻止交付；只允许优化状态观察范围、命令合并、播放器生命周期、缓存与资源释放，禁止关Backdrop/形变/正常动效、压低人声或缩短播客内容。

### 20. 有界结构化诊断

迁移与播客播放共用事件信封，不共用业务状态机：

```text
timestamp / domain / event
runId? / stepId? / phase? / checkpointDigest? / attempt?
commandId? / transitionId? / mediaIdDigest? / transport? / bgmState?
completedUnits? / totalUnits? / durationMs? / errorClass?
```

- `mediaId` 只记录不可逆摘要；禁止正文、字幕、标题原文、配置值、密钥和音频内容。
- 迁移事件覆盖计划、批次、验证、清理、终态提交、失败分类和writer lease拒绝。
- 播放事件覆盖命令入队/完成、transition、旧回调拒绝、记忆checkpoint、BGM启动/停止/故障。
- 本地事件仓有固定容量和最旧优先滚动；写日志失败不得阻塞迁移或主音频。
- 单测验证事件顺序、关联字段、脱敏和容量上限；manual QA证据引用runId/transitionId，不靠模糊tag拼接。

## Risks / Trade-offs

- [迁移收口范围大] → 先用 registry适配现有幂等函数，再逐步移除旧入口；每移一条加源代码守卫。
- [全任务阻塞导致老用户等待长] → inspect先跳无变化项、真实数量进度、checkpoint恢复；不把任务偷偷挪到首页后。
- [双播放器有漂移] → BGM按墙钟1x运行；仅用户seek/切歌/片头边界重定位，禁止用倍速主position持续拉扯。
- [双音轨峰值] → BGM资产低峰值、比例≤30%、真机试听；人声不降、不加自动 duck。
- [程序化资产听感不足] → 视觉审阅不替代音频审阅；三类试听未通过即不交付。
- [状态拆分漏入口] → 系统媒体控制与UI控制统一走 Service transition，删除 MainActivity重复持久化。
- [启动主题不连续] → 用户已豁免效果图；按现有品牌资源、文字规格和真机逐帧叠加验收。
- [旧数据误加BGM] → eligibility必须同时满足明确 `synthesisOrigin=ANDROID_SYSTEM_TTS_ON_DEVICE`、generatedVersion≥14807和有效正文起点；null一律不加。

## Migration Plan

用户在 Phase 4 选择“彻底重写迁移与播放内核”，并选择保持现有功能范围、不再扩展。

1. 先以纯策略和失败注入测试定义新 MigrationEngine / PodcastPlaybackEngine 的完整契约。
2. 从旧实现提取仍有价值的纯数据转换算法；禁止保留旧启动编排、旧状态机或双写入口。
3. 在独立代码路径完成新引擎、registry、状态存储、冷启动壳和播放服务集成。
4. 同一切换任务内把所有调用方一次改接新引擎，并删除 `UpgradeMigrationManager`、旧 Controller编排、MainActivity重复持久化、AppContainer隐式迁移和Worker旧 schedule入口。
5. 用源码守卫证明最终构建只有一个迁移入口、一个播放状态机和一个记忆写入方；不允许“先留旧路以后再删”。
6. 新 provenance只写新生成播客，不批改历史 JSON。
7. 生成原创资产、完成音质测试和真机试听。
8. 最后更新版本号、README、UPGRADE；任何一项门禁未过不发布14807。

本 change 不提供向旧 APK的回滚数据路径。代码开发失败时向前修复；设备迁移运行失败依靠新引擎 checkpoint和保留旧源恢复。发布切换前必须用历史夹具证明新引擎可独立完成所有旧数据入口，不能靠旧编排兜底。

## 代码健康基线

Phase 4 改前只读检查：

- `:app:compileDebugKotlin`：通过，6秒。
- `:app:testReleaseUnitTest`：2999项中3项失败；失败为两个历史版本钉点和一个NPU运行库复制守卫。
- `:app:lintDebug`：18 errors、78 warnings、6 hints；首项为 API 34 `Bitmap.hasGainmap()` 未做lint可见门控。
- 综合健康分：6.1/10（NEEDS WORK）。

这些红项在本 change 之前已存在。审计必须决定哪些阻塞14807并写进tasks，禁止实施后把旧红误报为本 change 回归，也禁止未确认就扩大范围清全仓旧债。

Phase 4 用户已决：

- 三条旧单测守卫按当前真实契约修订，不改产品代码：历史版本钉点不再要求当前包回退；NPU守卫改锁随包开关/复制块已删除。
- 全部18个lint错误、78个警告和6个提示纳入14807并修到0，不使用baseline或全局禁用。
- lint修复属于代码健康清债，禁止改变已验收HDR/Live/Backdrop/Panel/Slider行为；每类修复后复跑对应回归守卫。

## 视觉预览规格

visual_preview.required: false  
platforms: [android]

用户已豁免效果图：普通冷启动只复用现有主题背景与品牌图标，按本文件已确认文字规格和实现后真机逐帧录屏/截图验收，不生成baseline/mockup/approved稿。

| screen_id | platform | 标题 | 入口/路由 | nav_steps（简要） | 变更摘要 |
|---|---|---|---|---|---|
| startup-normal | android | 普通冷启动画面 | 冷启动应用 | 强制停止后点应用图标 | 系统启动层与应用品牌启动壳视觉连续；无升级时不显示百分比 |

### 定稿标准

- 系统启动层退出到应用启动壳无白/黑闪、底色跳变或图标跳位。
- 使用 LightSpot 现有品牌图标和主题色，不另造不一致品牌。
- 不引入首页 Backdrop、Dialog、Panel 或列表树。
- 本 change 不要求 `visual-preview/approved/`；以waiver记录和真机逐帧证据替代。

## 项目记忆合规

- 迁移：mem-211 / 212 / 214 全部进入 registry、DCS probe和清理所有权。
- 启动：mem-007 / 090 / 091，升级完成后仍保持 Feed冷启动数据稳定，不让迁移与首页抢跑。
- 性能：mem-035 / 076 / 189，position只更新当前条目，不降Unified视觉或分叉滚动体系。
- 播客：mem-107，绝不触碰播客文章横竖屏 LazyListState。
- 文案：mem-058，启动壳和设置用户文案走统一展示组件。
- 推理：mem-010，动态音频成本不通过缩短内容规避。
- 流程：mem-042 / 083 / 151 / 182，向前修、完整文档、串行构建、守卫有规格依据。

## 统一审计报告
> 分支：main | 基线提交：6f1c7390 | 更新：2026-09-01T12:56:49+08:00

### 一句话结论

方案已完成产品、设计、工程、根因和项目记忆全量审计；阻断缺口均已写回，可进入实现。保留一项用户明确接受的风险：播放Service重建后BGM从该类型0位置重新开始，不恢复旧相位。

### 规格真改动

- 44项真实规格改动：42项ADDED、2项MODIFIED。
- 新能力覆盖版本感知迁移、品牌冷启动壳、播客播放状态、动态BGM；修改播客编码、配置导入导出和DCS升级策略。
- DCS两项MODIFIED仅改变升级选择/承载与新装行为，不丢失既有按link指纹恢复场景。

### 阶段状态

| 审计段 | 状态 | 结论 |
|---|---|---|
| 问题澄清 | DONE | 根因与目标明确，无需扩大范围 |
| 代码健康 | DONE_WITH_CONCERNS | 6.1/10；3条过时守卫和全部lint债已纳入先修任务 |
| 产品/范围 | DONE | HOLD SCOPE；迁移和播放内核彻底切换，不保留双编排 |
| 设计 | DONE | 普通启动logo-only；升级无卡片全屏布局；视觉效果图已正式豁免 |
| 工程 | DONE_WITH_CONCERNS | 单写者、命令actor、状态通道、清理终态、失败恢复和性能预算已闭环 |
| 根因 | DONE | 固定迁移进度、无条件刷新、失败推进版本及播客position丢失均由源码证实 |
| 规格检查 | DONE | `openspec validate --strict --json` 通过 |

### 你已确认的决定

- 迁移停滞必须先确认旧writer停止；安全停止后自动重试一次，否则fail closed。
- 播客所有UI/系统命令进入Service单消费者actor，迟到transition回调失效。
- Application、生命周期、Scheduler、Worker和Service全部受StartupGate约束。
- Service内PlaybackStateStore唯一写；MainActivity/Pager/非当前Tab不订阅高频progress。
- BGM按墙钟1x运行；Service重建后从BGM 0位置开始的相位不连续风险已接受。
- 播客脚本来源与语音合成来源分离；仅14807+本机Android系统TTS且正文起点有效时启用BGM。
- 播放位置独立存储，每15秒checkpoint；记忆关闭时任何路径都不写。
- BGM不加运行时limiter/ducking，以资产headroom和30%离线混音门禁保护人声100%。
- 严格性能门槛：列表卡顿率≤基线+1个百分点、CPU≤+3个百分点、PSS≤+16MB、30分钟underrun=0。
- 普通启动只显示背景+品牌图标；升级采用无卡片全屏Column；TalkBack只自动播报阶段。
- 视觉效果图正式豁免，改用现有品牌资源、文字规格和真机逐帧证据。

### 待你决定

本关无待决策项。

### 专业修改摘要

- 迁移：增加双代状态快照、manifest/step schema指纹、writer lease、四类失败、完整storage catalog黄金夹具和可恢复终态清理。
- 启动：增加全进程启动所有权、显式三层接口与Ready token、无卡片进度壳、无障碍和主题/旋转状态保持。
- 播放：增加单写多读状态仓、串行命令actor、独立位置存储、全链路重组隔离和系统媒体命令原子切歌。
- 动态音频：增加来源真值表、双时钟、预览revision、资产峰值与严格运行预算、故障隔离和结构化诊断。
- 测试：补齐历史夹具、强杀恢复、并发切歌、倍速BGM、性能/资源、TalkBack及真机证据矩阵。

### 明确不做（NOT in scope）

- 不给14807以前的播客补片头、BGM或来源字段。
- 不给云端语音合成或双人云播客叠加本地BGM。
- 不把BGM烘焙进M4A，不持久化Service回收前的BGM相位。
- 不支持破坏性清理后的旧APK降级读取。
- 不改播客文章页共享LazyListState或统一列表滚动架构。
- 不新增联网下载、云端素材、Haze、玻璃降级或额外视觉特效。

Memory 合规：PASS（mem-010、035、042、058、076、083、090、091、107、151、182、188、189、211、212、214）

**VERDICT:** 可实施（DONE_WITH_CONCERNS：仅保留用户已接受的Service重建BGM相位不连续风险）

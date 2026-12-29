# 业务架构治理 — 1.4.8.10（v14810-system-fixes）

> 来源：Phase 1 探索（六路并行定位）+ Phase 4 审计。本文是「架构优化 1」的交付物：分层、耦合点、热点逐项处置。

## 1. 分层现状

| 层 | 代表类 | 职责 |
|---|---|---|
| Application 入口 | `LightSpotApp`、`MainActivity` | AppContainer.init、迁移门控、Coil/保活/ProcessLifecycle；Compose 根 |
| DI / 进程单例 | `AppContainer` | 40+ DataStore、Repository、LLM/播客/图片/迁移/冷启动协调；`appScope` |
| 启动/迁移 | `MigrationStateBootstrap`、`VersionAwareMigrationEngine` | 版本升级隔离、存储迁移 |
| 数据-Feed | `FeedCacheDataStore`、`FeedRepository`、`ArticleDetailSnapshotRepository` | 列表 JSON、正文/译文/sidecar、详情快照、RSS 拉取/合并/prune |
| 数据-AI/向量 | `SqliteVectorStore`×2、`LlmTaskRouter`、`OnDeviceTaskQueue`、`SemanticSearchHelper` | 预向量化、推理路由、KNN |
| 协调器 | `InferenceTaskCoordinator`、`PreVecScheduler`、`AiInsightBatchScheduler`、`AiProfileScheduler`、`PodcastPlaybackController`、`PanelCoordinatorViewModel` | 推理队列/进度、预向量化门控、速览批处理、画像、播客、全局 Panel |
| ViewModel | `HomeViewModel`（中枢）+ 19 个页面 VM | 页面状态切片 |
| Screen/导航壳 | Tab(0/1/2) + `openSubPage` 字符串 + 文章 overlay + ChildPane 栈（**无 NavHost**） | 页面编排 |
| Unified/Business | `ui/unified/*`、`ui/business/*` | 纯视觉 / 业务 UI |
| 性能门控 | `UiPerformanceCoordinator`、`ResourcePressureState`、`PreVecRunModeGate` | 转场/滚动保护窗、资源压力广播 |

## 2. 耦合点清单（与处置）

| 符号 | 被谁直接读写 | 风险 | 处置 |
|---|---|---|---|
| `AppContainer` | 50+ 文件；Screen 层 Home/Article/DataCleanup/MainActivity | 单点变更牵全局 | **本 change 清偿 Screen 直读**（9.6–9.8）；进程门控三豁免保留 |
| `InferenceTaskCoordinator` | HomeVM、推理列表 VM、PodcastVM、画像 VM、队列、Router、Service | 多方写阶段/状态 | 1.1 已加基础设施阶段覆写守卫（`InferencePhaseUpdatePolicy`） |
| `LlmTaskRouter` | Home、清理、设置、推理列表、PreVec、Service | 能力开关/模型加载影响全部 AI 路径 | 治理文档登记；不改接口 |
| `PreVecScheduler` + `PreVecRunModeGate` | AppContainer、ProcessLifecycle、MainActivity、HomeVM | 前后台/锁屏互斥状态分散 | 登记；不动 |
| `FeedRepository`/`FeedCacheDataStore` | HomeVM、ArticleScreen、CacheCleaner、清理、导入导出 | 共用写锁竞态 | 5.x 缓存契约统一读写键；竞态仍靠 `feedListMutationMutex` |
| `ArticleDetailSnapshotRepository` | FeedRepository 写后 scheduleRebuild；openArticle 读 | 双写 | 9.5 队列积压治理 |
| `uiPerformanceProtected`/`ResourcePressureState` | ArticleHelper、Dialog、Panel、PreVec、驻留、快照 | 保护窗连锁 | 5.4 起后台 IO 预取不再被 UI 窗整体阻塞（热/低内存/推理活跃仍跳过） |
| `SemanticSearchHelper`+`vectorStore` | HomeVM、CacheCleaner、DataCleanup、AI 搜索 | 清理遗漏脏数据 | 9.2 持久层文档登记清理联动 |
| `PodcastPlaybackController` | MainActivity、PodcastVM、ArticleScreen | 跨 Tab 播放态 | 登记；不动 |
| `MainActivity.homeViewModelRef` | AutoTest、清理取消 | 生命周期边界模糊 | 登记；不动 |

## 3. 跳转/滑动热点逐项处置

| # | 热点 | 处置 |
|---|---|---|
| 1 | `HomeViewModel` Factory `runBlocking(IO)` 等冷启动 feed | **修复（9.4）**：改挂起+首帧后补 |
| 2 | AppContainer init 即 IO 预热 feed + 大量 DataStore 构造并行 | 缓修：init 峰值需真机 profiling 佐证，列入后续 |
| 3 | openArticle 入口 `setUiPerformanceProtected(true)` 广播连锁 | 缓修：保护窗是既有设计；5.4 已缩其误伤面 |
| 4 | earlyIO 与转场叠窗 | 缓修：已有 NavigationPerfBooster/错峰挂载 |
| 5 | 文章进/退场 Home 快照 freeze/blit | 缓修：既有机制 |
| 6 | 列表滚动误触 RecordThenBlit | 缓修：已有 DirectDraw 注释与守卫 |
| 7 | 每卡片 `articleInsightDataStore.observe(link)` N 路订阅 | **修复（9.4）**：收敛为 VM 切片 |
| 8 | HomeScreen 直读 readLaterDataStore 做分流同步 | **修复（9.6）**：收口 HomeViewModel |
| 9 | 进页 `ensureEmbeddingLoaded` 触发 native load | 缓修：进程门控豁免，属既有设计 |
| 10 | HomeVM init IO 与首帧竞争 | 部分修复（9.4 同批） |
| 11 | feedCacheWarmupMeta 整表替换 | 缓修：已有 shouldDeferFeedListReplace |
| 12 | Coil 解码并发 2 与 measure 争 CPU | 缓修：既有权衡 |
| 13 | 首帧后 hydratePackedVectorIndexes 全表灌 | 缓修：大库真机数据不足 |
| 14 | 快照 rebuild 保护窗重试积压 | **修复（9.5）** |
| 15 | `getArticleBlockCacheMap()` 全目录扫 | **修复（9.5）**：移出首帧批量路径 |
| 16 | 设置主列表 + 子页双 LazyColumn | 缓修：未见实测问题 |
| 17 | Panel/Dialog 开关保护窗 | 缓修：既有设计 |

## 4. 量化验收（STOP_2 决策落地）

1. 冷启动到首帧可交互不劣于 1.4.8.09 基线（真机对照）。
2. 资讯列表快速滑动无肉眼可见掉帧（真机对照）。
3. 打开文章转场 340ms 内无白屏/卡顿。
4. 既有回归单测全绿 + 本 change 新增契约单测全绿。

## 5. 不做（边界）

- 不重构 NavHost；不动 Backdrop 采样架构；不动 HDR/Live 角标体系；不降视觉/动效修性能；进程门控三豁免不动。

## 6. Screen ↔ VM ↔ 数据层 逐页依赖图（9.8）

| 页面 | 本页 VM | 数据层（经 VM） | 备注 |
|---|---|---|---|
| HomeScreen | HomeViewModel | feedRepository / readLater / articleInsight / topicClassification / aiUserProfile（切片） | 守卫 `HomeScreenSubscriptionGuardTest` 全绿；同文件 internal helper 由 VM 调用（合规） |
| ArticleScreen | HomeViewModel（共享，v14810 已收口 13 组切片） | feedRepository / imageCache / topicClassification / questionBox / readLater / nativeArticle / podcastPlayback | 守卫 `ArticleScreenNoAppContainerGuardTest`；FullscreenImageOverlay 根层宿主两处直读登记缓修 |
| SettingsScreen | 纯回调（无数据订阅） | — | 守卫 `SettingsScreenNoAppContainerGuardTest` |
| 设置子页（清理/权限/导入导出/播客个性化/画像等） | 各自 VM | 各自 DataStore | 合规 |
| 列表页（稍后读/主题/推理/不感兴趣等） | 各自 VM | 各自 DataStore | 合规（mem-231） |
| DataCleanupScreen | DataCleanupViewModel（同文件内嵌，合规：VM 可装配 AppContainer） | 各清理目标 | 合规 |

**清偿结论**：Screen 层数据直读已清零（三豁免除外）；遗留仅 FullscreenImageOverlay 根层宿主两点（须穿透 MainActivity→Host 链，缓修登记）。

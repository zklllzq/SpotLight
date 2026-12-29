---
type: Implementation Retrospective
title: Implementation — v14810-system-fixes
description: Phase artifact (implementation-retrospective.md) for change v14810-system-fixes.
tags: [req-to-deliver, implementation, phase-5, v14810-system-fixes]
timestamp: 2026-09-06T01:26:35Z
change: v14810-system-fixes
---
# Implementation Retrospective

## Bug 修复链

### QA 第 1 轮（2026-09-06 真机反馈 6 bug + 3 优化）

| 现象 | 根因 | 最终解法 | 勿再犯 |
|---|---|---|---|
| 封面纯黑/加载慢（冷启动首次尤甚） | 5.1 的 pending 门把「L1 未命中 → null 不发请求」，Coil 盘/内存已有图也要等仓库 IO；滚动 defer 期间永不解除 | 首帧即给 http 模型（盘/内存立即显示），pending 期仅禁网；pending 期禁网 miss 不标失败；检查完成未命中才放行网络 | 缓存命中契约禁「null 门」挡本地缓存；禁网用 networkCachePolicy，不是不发请求 |
| 面板/全应用小白条区域不沉浸 | AdaptiveScaffold 内容区 `contentPaddingBottom=navBarBottom` 把内容与页 Backdrop 录制区整体上移；面板内容被我加了 navigationBars 避让 | 页内容区 padding 归 0（列表可达性由列表自身 contentPadding 保证）；面板内容随背板一起延伸 | 沉浸 = 内容延伸 + 列表自管 contentPadding，不是布局层 padding |
| 冷启动变慢/解锁后崩 | 既有缺陷：后台/解锁瞬间 `syncPreVectorizationBackgroundKeepAlive` 主线程 startForegroundService → ForegroundServiceStartNotAllowedException 杀进程（log 02:09:37，重启 2679ms） | `InferenceService.start` 捕获 FGS-not-allowed + IllegalState，跳过本次、状态保留、下次前台再起 | 起 FGS 必须 catch；OEM 解锁窗口不等于 TOP 态 |
| 不感兴趣整理一直「已暂停」 | ① 我新增的 `runOnceIfNeeded` 置 pending 但不唤醒；② UI 映射 pending+无待编码也显示 Paused | 置 pending 后立即 `wakeNotInterestedConsolidation()`；无待编码且无车道占用时状态改 NotStarted（待运行） | 置 pending 必须配唤醒；UI 状态映射要区分「被阻塞」与「待运行」 |
| 不感兴趣列表 1970 年/错标题 | 既有：link-only 占位快照（PLACEHOLDER_PUB_DATE + URL 片段标题）进列表 | 列表过滤 `isPlaceholderFeedItem` + VM 后台回填真实元数据（找到才写回） | 占位存根不得直接进展示列表 |
| 非 N/M 任务 LiveUpdate 进度条恒 100% | 不定进度也挂了全长分段（单段满长在 ColorOS 渲染成恒 100%） | indeterminate 时不挂分段（`shouldAttachDeterminateSegments`） | ProgressStyle 分段只给确定进度 |
| 全屏看图滑几张后恒「加载中」 | 既有（mem-045）：cleanup 逐出 `decodedByPage` 条目后，仍在组合内页面的 LaunchedEffect key 不变不重启 | 解码代际 `fullscreenDecodeGeneration`：逐出后 bump 并纳入 effect key | 状态 map 逐出必须配 effect 重启机制 |
| LiveUpdate 胶囊文案与标题不一致 | chip 走 message 嗅探而非标题 | 无进度数字时 chip = 标题 | chip 与标题同源 |
| 文章页标题字重偏细 | 顶栏/正文标题 SemiBold(600) 在该机视觉偏细 | 统一 `ArticleTitleFontWeight = FontWeight(650)`（粗一档、不到 Bold） | 顶栏与正文标题字重同源 |

### QA 第 2 轮（2026-09-06 02:36 反馈 2 项）

| 现象 | 根因 | 最终解法 | 勿再犯 |
|---|---|---|---|
| 冷启动依旧比 head 慢 | **对照实验证伪回归**：HEAD 代码 + 同 versionCode(14810) + 同 debug 形态 = 2313/2371/2639ms，与本 change 2309-3014ms 同档；第 1 轮 HEAD 0.8s 是降级崩溃假象（MigrationDowngradeException 14810→14809 崩溃环），release 521ms 是 AOT 形态差异 | 非代码回归，不改代码；补 14810 迁移声明（noStorageChanges，对齐 14808/14809 惯例） | 版本对照测量必须同 versionCode 同构建形态；降级安装会触发迁移拒绝崩溃环 |
| 不感兴趣整理一直已暂停（修复后仍） | 用户设备 **AI 搜索（Embedding）能力关闭**（log：「mainLoop: AI 搜索已关闭，跳过预向量化」）→ 无向量可 encode → awaiting 永不排空 → 卡 Paused；与前台任务无关 | UI 映射加 capabilityDisabled 分支：显示「不可用：需开启 AI 搜索（Embedding）后才能整理」，不再冒充「已暂停」；pending 标记保留，开启能力后自动整理 | 能力关闭时状态要诚实（Unavailable），不得显示误导性 Paused |

### QA 第 3 轮（2026-09-06 release 真机反馈 1 项）

| 现象 | 根因 | 最终解法 | 勿再犯 |
|---|---|---|---|
| 刷新后新资讯封面空白，滑动仍空白，回顶才出现 | **Coil3 默认 `AsyncImageModelEqualityDelegate.Default` 只比 context/data/memoryCacheKey/diskCacheKey/sizeResolver/scale/precision，不比 `networkCachePolicy`/`httpHeaders`**（3.5.0 字节码确认）：pending 禁网期新 URL 首次请求盘/内存 miss → onError 按设计吞掉；pending 结束放行网络后请求重建但被 Coil 判「相等」不重发 → 永久空白；回顶 Lite 交换销毁 painter 才重发。同隐患致 `coverRetryWithReferer` 的 Referer 重试从未真正执行（既有潜伏） | 记录 `pendingCoverMissed`；`coverRequestRevision`（Referer 重试=2 / pending miss 放行=1 / 否则=0）+ `key(coverRequestRevision)` 重建 painter 强制重发；盘/内存命中已显示时 revision 不变不重建，避免可见封面闪烁 | 用 Coil `networkCachePolicy`/`httpHeaders` 做动态门控时，必须配 painter 重建机制（key/自定义相等委托/cacheKey 变化），策略翻转本身不触发重发 |

### QA 第 4 轮（2026-09-06 release 反馈「自动缓存又没生效」）

| 现象 | 根因 | 最终解法 | 勿再犯 |
|---|---|---|---|
| 自动缓存文章迟迟不跑，像没生效 | 三因叠加：① 冷启动 `feed_cache_flow` 撞上 ColorOS HANS 后台联网防火墙窗口（进程已起、UID 未完成 fg 切换，log 实锤 `Destroyed live tcp sockets for uids` → `state to fg` 间隔 ~1s），`hasValidatedInternet`=false 跳过且**无补偿重试**；② 保活 overlay 摘除引起 27ms ON_STOP/ON_START 闪烁，`onAppBackground` 立即取消前台延迟触发并误启动 `lifecycle_background` 运行；③ `triggerNow` 把整轮运行（实测 2分51秒/50 篇）锁在 `triggerMutex` 里，期间前台/刷新触发全部排队阻塞 | 架构分层修复：**运行层**（`ArticleContentAutoCache`）统一收口——`scheduleForArticleBodyCached` 后处理从调度器下沉（两入口行为一致）+ `network_not_allowed` 补偿（前台时 15s 后用最新快照补一轮，连续上限 2 次）；**触发层**（`ArticleAutoCacheRuntimeScheduler`）只触发不运行——`triggerNow` 锁内只做节流判定即走运行层 `schedule` 队列（合并/串行/不阻塞/补轮用最新快照），前后台改稳定态（ON_STOP 去抖 1s 才提交后台副作用，回前台撤销） | 生命周期副作用须以「稳定态」为准（ProcessLifecycleOwner 700ms 去抖之外仍有 overlay 摘除闪烁）；调度锁不得覆盖整轮运行；环境受限类跳过（网络/能力）必须配补偿重试，否则首触发永久丢失 |

实测验证（debug 09:02-09:06）：overlay 闪烁复现（8-14ms）但 `lifecycle_background` 零触发；前台触发 6.5s 后正常发出并进队列；长运行（2m51s）期间触发不阻塞，结束后队列用最新快照补轮。

### Task 9.7 清偿 ArticleScreen 直读 AppContainer（行为等价，仅改数据来源路径）

ArticleScreen 共享 HomeViewModel（无独立 VM）；在 HomeViewModel 上补切片方法/复用已有 StateFlow，Screen 改调 viewModel。`HomeViewModelDependencies` 新增 4 个依赖字段（`questionBoxDataStore` / `nativeArticleDataStore` / `articleContentEngine` / `podcastPlaybackController`），仅 `fromAppContainer` 一处装配。

改动前/后数据来源对照（位置 → 原 → 新）：

| 位置（ArticleScreen.kt） | 原 AppContainer.X | 新 viewModel.Y |
|---|---|---|
| `rememberArticleBlocksState` 磁盘解析 | `feedRepository.getArticleBlockCache` / `saveArticleBlockCache` | `getArticleBlockCacheEntry` / `saveArticleBlockCacheEntry` |
| `rememberArticleBlocksState` 全文合并 | `articleContentEngine.mergeAndPersistFullTextIfBetter` | `mergeAndPersistArticleFullTextIfBetter` |
| `rememberArticleBlocksState` 译文 sidecar | `feedRepository.getArticleDisplayCopySidecarEntry` / `saveArticleTranslatedDisplayCopy` | `getArticleDisplayCopySidecarEntry` / `saveArticleTranslatedDisplayCopy` |
| `rememberArticleBlocksState` 原生正文开关 | `nativeArticleDataStore.isNativeArticleEnabled()` | `isNativeArticleEnabled()` |
| `ArticleScreen` 播客跨窗暂停/恢复 | `podcastPlaybackController` | `podcastPlaybackController`（VM 透传 getter；控制逻辑未动，治理文档登记不变） |
| `ArticleScreen` 主题分类快照 | `topicClassificationDataStore.getTagToTopic()` / `getCustomTopics()` | `getArticleTagToTopicSnapshot()` / `getArticleCustomTopicsSnapshot()` |
| `ArticleScreen` 主题分类/画像订阅 | `topicClassificationDataStore.tagToTopic` / `customTopics` / `aiUserProfileDataStore.profileFlow` collect | 复用 VM 已有 `topicClassificationTagToTopic` / `topicClassificationCustomTopics` / `aiUserProfile` StateFlow |
| `ArticleScreen` 问题盒子 | `questionBoxDataStore.upsert` | `upsertQuestionBoxEntry` |
| `ArticleScreen` 加入稍后读 | `readLinksDataStore.removeRead` / `readLaterDataStore.addOrUpdate` | `removeReadLink` / `addOrUpdateReadLaterEntry` |
| `ArticleScreen` WAF 解锁后读块缓存 | `feedRepository.getArticleBlockCache` | `getArticleBlockCacheEntry` |
| `ArticleScreen` 详情窗 debug 摘要 | `semanticSearchHelper.snapshotRecentPreVecChunkSummary` | `snapshotRecentPreVecChunkSummary` |
| `ArticleScreen` 速览按需加载 | `articleInsightDataStore.get` / `getBatch` ×2 | `getArticleInsight` / `getArticleInsightsBatch` |
| `ArticleScreen` 正文内链打开 | `feedRepository.getCachedItemByLink` / `getCachedOnly` | `getCachedFeedItemByLink` / `getCachedFeedItemsOnly` |

未动（按 task 9.7 规则 3/4 登记）：

- 顶层 suspend helper（非组合体，不算违规）：`decodeBitmapForFullscreen` / `decodeDrawableForFullscreen`（`imageCacheCoordinator` ×4）、`loadFullscreenInlineSvg`（`feedRepository` SVG sidecar/raster ×2）、`resolveArticleDisplayBlocksForUi`（`feedRepository`）。
- `FullscreenImageOverlay`（`hdrCapabilitiesRepository`、`feedRepository.peekArticleMediaSidecarEntry`）：由 MainActivity 根层 `ArticleFullscreenGalleryHost` 渲染，不在 `ArticleScreen` 调用树内；收口须穿透 MainActivity 根宿主链，超出本 task 范围。

守卫：新增 `ArticleScreenNoAppContainerGuardTest`（ArticleScreen 函数体 + `rememberArticleBlocksState` 块扫描 + VM 切片存在性断言）。

## 组件回归风险

- `UnifiedPanel`（沉浸 insets + 圆角来源）：影响全部 GlobalPanel 页面；守卫 `UnifiedPanelImmersiveInsetsTest`/`UnifiedPanelShapeTest` + 真机 B2/B7。
- `UnifiedGlassSurface.rememberUnifiedPanelSheetShape` 改公共组件：底栏岛/弹窗共用形状函数签名保留默认参数兼容。
- `UnifiedInteractiveChrome` 松手抑制：底栏/Rail 拖动选择依赖 `suppressAfterScroll=false` 默认；菜单显式 true。
- `FeedCardCoverImage` pending 门：首帧视觉不变（封面 alpha 本就 0 待揭示）；快速滑动期封面不再联网（契约要求）。
- `SegmentedTimelineBar` 图例多行：详情页布局变高属预期。
- `ModalBottomSheet` contentWindowInsets=0：面板内容区已自行 navigationBars 避让；各面板内容底 padding 真机回归（B2）。

## 反复修改与试错

- `SystemDisplayCornersTest` 两轮修测试自身（dp 导入缺失 / CornerRadius 包名 / 守卫锚点跟结构）——测试写法问题，非产品逻辑。
- `SettingsCardRowConventionTest` 横屏卡锚点：卡从调试区移「界面显示」组，锚点跟结构走（unit-test-guard-conventions）。
- `InferenceThermalSnapshotTest` 守卫锚点 `taskCompleted` → 实际函数 `finishForegroundWork`（taskCompleted 是其转发）。
- `V14809VersionPinGuardTest` 版本 bump 后转历史钉点（对齐 V14808 范式），新增 V14810 钉点。
- `NotInterestedConfirmDialogGuardTest`：行为有意变更（全空可确认），改断言对齐。
- 全量重跑（--rerun-tasks）遇编译器 OOM 一次（环境内存），增量构建正常；非代码问题。

## 最终行为

- 8 bug + 9 优化 + 2 架构治理全部落地，33 任务完成；3495 单测全绿；debug/release 双构建错误 0、警告各 1（m3 internal 抑制元警告，mem-233 确认现行写法，用户 accept-risk）。
- 版本 1.4.8.10 / 14810；UPGRADE 新块七主题；README 同步。
- 缓修登记：HomeViewModel Factory runBlocking 兜底（预热路径已零等待）、FullscreenImageOverlay 根层两处直读、架构热点缓修项（治理文档 §3）。

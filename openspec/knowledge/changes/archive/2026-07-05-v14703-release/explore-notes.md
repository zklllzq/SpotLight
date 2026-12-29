---
type: Explore Notes
title: Explore — v14703-release
description: Phase 1 探索结论（req-to-deliver）。基于 Plan 模式 5 路并行 subagent 调研 + graphify query 综合。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-07-04T16:02:00+08:00
change: v14703-release
---

## 元数据

- **investigator**: skipped — 用户已基于 Plan 模式产出 5 路并行 subagent 调研报告（资讯视频/图片动画/正文链接、UnifiedPanel/UnifiedDialog、端侧 LLM/后台任务、统一视觉组件、AI 能力管理设置页），plan 文件已含完整模块定位/行号/架构简述，主线程无需再派 cavecrew-investigator。
- **graphify_bootstrap**: exists — `{projectRoot}/graphify-out/graph.json` 已存在，直接 §query。两次 query 共 358 节点，覆盖 13 项需求全部关键模块（ArticleScreen/VideoBlockView/UnifiedPanel/UnifiedDialog/UnifiedTopBar/UnifiedButton/UnifiedTextField/AdaptiveScaffold/AiCapabilitySettingsScreen/PreVecScheduler/AiInsightBatchScheduler/OnDeviceModelResidencyController/LlmTaskRouter/InferenceService 等）。
- **plan 文件**: `/Users/kevincheung/.cursor/plans/1.4.7.03_升级计划_9d365327.plan.md`（26.6K，含 7 阶段 A-G 详细改造路径）。
- **工作版本名**: `v14703-release`（待 STOP_1 确认；亦可按主题拆多 change）。
- **版本号意图**: 用户消息首字「1.4.7.03」明示版本 bump → Phase 3 立项时纳入 version_bump task。
- **openspec 状态**: `openspec list --json` → `{"changes":[]}`，无活跃 change，Phase 3 须 `openspec new`。

## 需求概览（13 项 → 7 阶段）

| 阶段 | 项 | 主题 |
|------|----|------|
| A1 | 视频适配 | diantv.tmtpost.com 直链 mp4 在资讯内容页内播放 |
| A2 | 正文链接 | 命中本地缓存文章的链接打开详情页，动效与正常进入资讯一致 |
| B | 图片动画 | 内容页图片↔全屏查看过渡优化 + GIF 圆角过渡修复 |
| C1-C4 | 面板/弹窗 | 收敛分支到 UnifiedPanel/UnifiedDialog；移除背后遮罩 blur 保留暗色；修复背板毛玻璃不生效；统一背板色/透明度/模糊 token；修复内容未撑满拉到 max |
| D1 | 顶栏 | 背景板色=页面背景色（保留毛玻璃）；内容上划 16dp 后底板柔和出现；全盘收归统一组件 |
| D2 | 输入框 | 底板色与嵌入背板区分（对齐顶栏内 UnifiedButton scrim）；移除阴影参考统一底部组件阴影 |
| D3 | 按钮 | UnifiedButton 系列不可点击时 icon+文字置灰（参考资讯已读 0.45 alpha） |
| D4 | 横屏侧栏 | 左侧边栏底板改主题色蓝（亮暗色区分）保留毛玻璃 |
| E1 | LLM 保活 | 减少端模驻留后切后台切前台界面重刷重载 |
| E2 | 后台任务 | 修复预向量化/增强预向量化/不感兴趣整理在后台/锁屏息屏假运行 |
| F | AI 分流速览 | 修复分流结束后批次计算不准、过段时间又补批次 |
| G | AI 能力管理设置页 | 重构为卡片组+开关+UnifiedMenuSettingRow |

## 模块定位（caveman lite · 按 7 阶段）

### 阶段 A1 — 视频适配
- `util/video/VideoSourceResolver.kt` L18, L100-156 — 直链正则 `\.(mp4|webm|m3u8|mpd)([?#]|$)` 已能匹配 diantv `.mp4?`；需加域名白名单 + 处理 token query 透传
- `data/parser/ArticleContentParser.kt` L840-872 `parseVideoElement` / L950-972 `parseIframeAsVideo` — 增补 `data-src`/JS 变量抽取
- `ui/article/video/VideoBlockView.kt` L91-301, L404+ `InlineDirectStreamContainer` — inline ExoPlayer
- `ui/business/VideoPlayerView.kt` L59+ — ExoPlayer 封装，需带 token query + Referer/UA header
- `ui/VideoPlayerActivity.kt` L44-390 — 全屏播放 Activity（B 站适配参考链）
- `util/video/BilibiliEmbedHelper.kt` L10-40 — B 站嵌入 URL 构造（参考「适配后效果方式」）
- `util/video/VideoProviderCoverFetcher.kt` — 封面拉取
- `app/src/test/java/.../util/video/VideoSourceResolverTest.kt` — 单测加 diantv 用例

### 阶段 A2 — 正文链接打开缓存文章
- `ui/article/ArticleInlineLinkCollect.kt` L12-71 `collectInlineArticleLinks` — 扩展缓存命中范围（联合 `ArticleBlockCacheFileStore`）
- `ui/screens/ArticleScreen.kt` L2460-2505 `onLinkClick` — 优先级链：视频→FeedItem→block 缓存→外开
- `data/source/FeedRepository.kt` L754-756 `getCachedItemByLink`
- `data/prefs/ArticleBlockCacheFileStore.kt` L11-38 — 按 link hash 单文件 JSON
- `ArticleDetailOverlay.kt` L78-129 — 详情页 `AnimatedVisibility` + 横向 slide
- `ui/navigation/NavTransitions.kt` L22-80 `detailEnter`/`detailPopExit` — 300ms slide
- `MainActivity.kt` L1646-1671 — `ArticleDetailOverlay` 挂载
- `ui/article/NativeArticleRenderer.kt` L732-741 `buildSpansAnnotatedString` — 链接样式区分

### 阶段 B — 图片全屏过渡 + GIF 圆角
- `ui/business/UnifiedImage.kt` L100+ — 静态图（Coil3 SubcomposeAsyncImage）
- `ui/unified/UnifiedAnimatedImage.kt` L34-151 — GIF 组件
- `ui/article/ArticleBodyImage.kt` L47-379 — 三阶段管线 Cached/FirstLoadReliableHtml/FirstLoad
- `ui/article/NativeArticleRenderer.kt` L1096-1097, L1345-1399 `ImageBlockView` — 20dp 圆角 + 阴影
- `ui/article/ArticleFullscreenGalleryAnchorRegistry.kt` L23-51 — 锚点注册
- `ui/article/ArticleFullscreenGalleryCoordinator.kt` L15-71 — 打开协调器
- `ui/screens/ArticleFullscreenGallery.kt` L45-142 — hero 控制器/宿主（`heroProgress` 320ms）
- `ui/screens/ArticleFullscreenGalleryHero.kt` L22-154 `computeHeroDisplayRect`/`computeHeroCornerMorphProgress` — hero 数学
- `ui/screens/ArticleScreen.kt` L682-1007 `FullscreenImageOverlay` — 全屏 PhotoView；L777-818 圆角 morph；L394-407 `applyHeroPhasePhotoViewFit` GIF hero 阶段；L964-987 GIF `AnimatedDrawable`
- `MainActivity.kt` ~L1712 — `ArticleFullscreenGalleryHost` 根层挂载

### 阶段 C — 统一面板/弹窗
- `ui/components/UnifiedPanel.kt` L348 `UnifiedPanel` / L640 `UnifiedPanelWithDialogHost` / L1536 `GlobalPanelHost` / L574-593 高度逻辑 / L501-524 窗口 blurBehind / L656-665 scrim
- `ui/unified/UnifiedPanelBlur.kt` L15, L25-40 `unifiedPanelBackgroundBlur`（页内 Compose BlurEffect 8dp，待移除）
- `ui/unified/UnifiedGlassSurface.kt` L297-305 `unifiedOverlayContainerColor` / L317 `UnifiedPanelGlassBackground`（背板，仅 tint 无 Haze，待修复）
- `ui/unified/UnifiedShellPanelOverlay.kt` L20-28 — shell scrim
- `ui/unified/FrostedChrome.kt` L73 `UnifiedOverlayBackdropScrimAlpha`=0.24 / L248 `FrostedChromeWindowBlurBehindRadius`=64 / L92 `FrostedChromeBlurRadius`=20dp（Haze）
- `ui/unified/UnifiedDialog.kt` L404 `UnifiedDialog` / L128 `UnifiedDialogWindowHost` / L158-199 `applyDialogWindowEffects`（窗口 dim+blurBehind）
- 分支浮层：`PodcastFullScreenSlideLayer.kt` L42 / `ArticleFullscreenGallery.kt` L83 / `UnifiedMenu.kt` L345, L907 / `ArticleScreen.kt` L2201 全屏视频裸 Dialog（规范媒体例外）
- 死代码：`FrostedChrome.kt` L340 `FrostedLShapeChrome` / `UnifiedNavigationRail.kt`（无引用）
- 调用点清单见 plan 阶段 C1

### 阶段 D — 统一视觉组件
- `ui/unified/UnifiedTopBar.kt` L124-317 — 顶栏主体；L157-180 背板绘制分支；L64-65 `LocalFrostedBackplateAlpha` deprecated 恒 1f（待重新激活为动画值）
- `ui/unified/TopBarFrostedBackdrop.kt` L96-150 `TopBarFrostedBackdropHost` / L153-189 `UnifiedTopBarPageShell` — hazeSource + overlay 顶栏
- `ui/unified/FrostedChrome.kt` L40-43 基色 White/0xFF242424 / L47-48 `frostedChromeBarColor` / L51-52 scrim 0.50/0.35 / L61-62 `unifiedButtonScrimAlpha` 0.62/0.45 / L169-181 `applyFrostedBarStyle` / L264-278 `FrostedBarBackgroundLayer` / L460-496 `NavigationRailFrostedStrip`
- `ui/unified/LiquidGlassBackgroundLayer.kt` L15-38 — Haze blurEffect + tint
- `ui/unified/UnifiedTextField.kt` L92-99 `unifiedTextFieldElevation`=1.dp / L271-315 `UnifiedSearchField` / L322-455 `UnifiedFormField` / L169-263 `CompactToolbarSearchField`
- `ui/unified/UnifiedButton.kt` L238-372 `UnifiedCircleButton`（disabled alpha 0.20/0.15 L302）/ L442-604 `UnifiedCapsuleButton`（disabled 无置灰）/ L611-667 `UnifiedTextActionButton`（disabled primary alpha 0.20/0.15 L621）
- `ui/screens/HomeScreenComponents.kt` L178 `ReadDimAlpha`=0.45f / L605-734 `FeedCard` readContentAlpha
- `ui/unified/AdaptiveScaffold.kt` L27, L41-42, L53-59 — Rail frosted strip
- `ui/theme/LightSpotTheme.kt` L30/L61 `primary` #165DFF/#337EFF / L32/L63 `primaryContainer` #F0F7FF/#141E38 / L215 `contentAreaBackground` #F0F1F2/#000000 / L216 `cardPanelBackground`
- 顶栏调用点：`HomeSearchFilterChrome`/`ArticleChrome`/`PodcastScreen`/`PodcastFullScreen`(L789 `backgroundColor=surface`)/`ReadLaterScreen`/`TopicClassificationScreen`/`InferenceTaskListScreen`/`AiSearchResultScreen`/`SettingsSubpageScaffold`；`SettingsScreen.kt` L74-85 无顶栏（待评估）

### 阶段 E — 端侧 LLM 保活 + 后台任务
- `data/llm/residency/OnDeviceModelResidencyController.kt` L46-80 — 驻留预载
- `data/llm/LlmTaskRouter.kt` L1745-1775 `preloadSummaryForResidency` / ~L6770 `runInboxTriage` / L3238-3250 `safeUnloadForRetry`
- `data/llm/residency/ResidencyRetryUnloadPolicy.kt` — 重试卸载策略
- `data/llm/OnDeviceTaskQueue.kt` L378-379 延迟卸载 / L798-804 `reconcileBackgroundTasksPausedIfStuck` / L811-819 `onAppResumed`（120s 无进度取消+resetEngine）
- `AppContainer.kt` L1175-1191 idleUnload wiring / L1193-1215 25-60s 卸载 / L390-393 `shouldRetainInferenceServiceForPreVectorization`
- `service/InferenceService.kt` L93-104 队列空 800ms 后 stop FGS
- `LightSpotApp.kt` L49-64 ProcessLifecycleOwner ON_START/ON_STOP / L135-161 `addKeepAliveOverlayIfNeeded`（1px overlay，无悬浮窗权限则 return）
- `MainActivity.kt` L277-285 onResume/onPause `setActivityResumedForPreVectorization`
- `core/startup/OnDeviceNpuBackgroundGate.kt` — 冷启动 20s + 推理后 45s 静默窗
- `data/llm/prevec/PreVecScheduler.kt` L1311 主循环 / L1304-1305 PAUSE_BACKGROUND_RESTRICTED / L1337-1339 ScreenStateMonitor refresh / L1354-1356 增强车道 / L1650-1730 不感兴趣整理 / L766 NPU 后台 gate / L413, L1049-1057 stall 诊断
- `data/llm/prevec/PreVecRunModeGate.kt` L10-19 三态 PAUSED_INTERACTIVE/RUNNING_CONCESSION/RUNNING_FULL
- `data/llm/prevec/PreVecWorkBlockers.kt` L85-96 阻塞条件
- `data/llm/prevec/PreVectorizationStallDiagnostics.kt` — stall 诊断
- `data/llm/prevec/PreVectorizationWakeLock.kt` — PARTIAL_WAKE_LOCK 4h 上限
- `data/llm/orchestration/ScreenStateMonitor.kt` — 屏幕状态轮询
- `ui/screens/HomeViewModel.kt` L2304-2338 `autoRefreshOnResume` 60s 防抖 30min 增量 / L589-601 `reconcileInboxTriageFromSnapshot`

### 阶段 F — AI 分流速览批次
- `data/llm/orchestration/AiInsightBatchScheduler.kt` L1023-1027 `initActiveBatchUiForWorker` frozenTotal / L568-592 `mergeInsightPendingQueue` / L780 `runBatchWorker` / L194-204 `handoffAfterInboxTriage`(TriageHandoff) / L541-565 fast path / L859-871 worker break / L880-884 `ensureFromFeedItem`
- `data/llm/orchestration/AiInsightScheduleOrchestration.kt` L39-40 bypassesTriageQueueGate / L70-72 withinTimeWindow / L76 `mergeInsightPendingQueue`
- `data/llm/orchestration/HomeForegroundPipeline.kt` L75-79 `shouldDeferInsightWorkerForActiveTriage` / L128-135 `shouldBumpBatchGeneration` / L139-178 `homeInboxDependencyChainRequest`
- `ui/screens/HomeViewModel.kt` L1402-1437 handoff 顺序（syncSkipLinksFromBuckets + lastAutoBumpKey + taskCompleted + handoffAfterInboxTriage）
- `data/llm/InferenceTaskCoordinator.kt` — `bumpBatchGeneration`/`preemptRunningInsightForIncomingTriage`
- `data/llm/ForegroundWorkLifecycle.kt`
- `data/insight/ArticleInsightRepository.kt`

### 阶段 G — AI 能力管理设置页
- `ui/screens/AiCapabilitySettingsScreen.kt` L66 主入口 / L108-257 12 张能力卡硬编码标题副标题 / L322-324 `Spacer(12.dp)` / L339 `UnifiedCard(Single)` / L367-495 4 个 `UnifiedCapsuleButton`+`UnifiedMenu`
- `ui/screens/LlmSettingsViewModel.kt` L64-80 状态字段 / L116 `modelMenuExpandedKey` / L138-150 `capabilitiesForRowId` / L157-176 `cloudPickerEnabledForRow` / L724 `setModelChoice` / L773 `setForcedLevel` / L806 `setCloudModel` / L816 `setLlmVariant` / L847-855 `toggleModelMenu`/`dismissModelMenu`
- `data/prefs/AiCapability.kt` — 能力枚举
- `data/prefs/MergedCapabilityGroups.kt` — 合并组
- `data/prefs/OnDeviceLlmDataStore.kt` `ModelChoice`
- `data/prefs/ForcedBackendTier.kt` — 端侧档位文案
- `data/remote/DeepSeekModel.kt` — 云端模型 Pro/Flash
- `ui/unified/UnifiedCard.kt` L61-312 — `UnifiedCardGroupPosition`/`groupPositionOf`/连体圆角/`SectionGroupGap`=16dp/`SectionLabelSpacingBelow`=6dp
- `ui/unified/UnifiedMenu.kt` L907-984 `UnifiedMenu`
- `ui/unified/UnifiedMenuSettingRow.kt` L23-75 — 卡片+菜单标准行（`onCardClick`+`UnifiedOptionValue`）
- `ui/unified/UnifiedSwitch.kt` L15-35
- 参考：`ui/screens/LlmSettingsScreen.kt` L155-166, L206-209, L217-241, L244-268, L338-362 — 卡片组+开关范式

## 历史记忆核对（Phase 1 §：边界与禁区、架构锚点、流程偏好）

> 逐条对照本项目 memory 54 条中 Phase 1 必读 §（边界与禁区 7 条、架构锚点 8 条、流程偏好 0 条「暂无」）。其余 § 在 Phase 2-6 按需再核。

### 边界与禁区

| mem | 教训 | 本需求核对 |
|-----|------|-----------|
| mem-001 | UnifiedDialog 长内容渐隐须 `VerticalScrollWithFadeEdge` 上层遮罩，禁 DstIn 裁切内容层 | **已核对** — 阶段 C 改 Dialog blur/背板时不得改渐隐实现，仅改 blur 分层 |
| mem-002 | GIF/`UnifiedAnimatedImage` 排除 static crossfade；正文 Cached 图直出无 crossfade；首次无 HTML 可信尺寸时静态图 280ms alpha | **已核对** — 阶段 B GIF 圆角过渡修复不得引入 crossfade 回归；仅改 hero 圆角 clip 动态化 |
| mem-003 | 顶/底/横屏 Rail 经 `LiquidGlassBackgroundLayer`→Haze 2.0 方案 B（1.4.6.22 参数）；minSdk 31，API≤30 降级已删；方案 C 搁置待 `haze-liquidglass` Maven | **已核对** — 阶段 D1/D4 改顶栏/Rail 底板色与 16dp 显隐时，必须沿用 `LiquidGlassBackgroundLayer` Haze 路径，禁止引入方案 C 自研 AGSL |
| mem-004 | 修复 chip 按压缩放裁切禁止改 padding/margin/contentPadding/行高（unified-components 边距铁律） | **已核对** — 阶段 D 改顶栏底板显隐/输入框/按钮置灰时不得动 chip 行边距冻结值 |
| mem-042 | 用户说回退一笔只动一笔；禁止 git restore 整文件、禁止私自对照 HEAD 当正确版还原 | **已核对** — 全流程遵守 no-rollback 铁律 |
| mem-020 | AI 速览 merge：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不得被 skip 过滤 | **已核对** — 阶段 F 改 handoff 顺序/skip 同步时严守此约束 |
| mem-021 | worker 须在 launch 前同步置 batchJob 并原子 claim workQueue；禁止 launch 体内才赋值 | **已核对** — 阶段 F worker stale generation 恢复不得违反 |
| mem-033 | taskId 重复致 LazyColumn key crash 须状态层 `enqueueForegroundTask` 守卫 + UI 层 `toForegroundStructure` 去重双层 | **待确认** — 阶段 G 改设置页卡片组列表时若涉及推理任务列表 key，须保持双层去重 |

### 架构锚点

| mem | 教训 | 本需求核对 |
|-----|------|-----------|
| mem-006 | Feed 封面单例 Coordinator + 优先 DataStore 灌 Coil | **不适用** — 本需求不涉 Feed 封面 |
| mem-007 | 冷启动稳定窗 ~8s 只 defer 列表全量替换，不 defer 后台 refreshFeeds | **已核对** — 阶段 E1 减少切前后台重刷时不得违反 |
| mem-013 | Feed 刷新 pending visible update 须在稳定窗/UI 保护解除时主动 flush | **已核对** — 阶段 E1 同上 |
| mem-017 | 前台 AI 须经 `ForegroundTaskExecutor` 租约后再 HTTP/JNI；禁止业务层抢先 `taskStarted` | **已核对** — 阶段 E2/F 改后台任务/分流时严守 |
| mem-023 | AI 速览 pending/worker/handoff 唯一权威 `AiInsightBatchScheduler` + `scheduleExecutionMutex`；VM 禁止裸 merge/clear pending | **已核对** — 阶段 F 改 handoff 顺序须在 BatchScheduler 内，VM 不裸 merge |
| mem-026 | 能力 disable batch 须 `ForegroundCapabilityLifecycle` + `cancelWithProgress`；禁止 `evictTasksForDisabledCapability` 裸 `taskCancelled` | **已核对** — 阶段 G 改设置页开关映射 DISABLED 时严守 |
| mem-034 | NPU 争用判定单一来源 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`；CPU/OpenCL embedding 不受主 LLM 加载阻塞 | **已核对** — 阶段 E2 改后台任务执行时不得旁路 Policy |
| mem-035 | N 个列表项各自订阅整份 `queueState` 做 N 次 map 引发重组风暴；须 per-task flow | **已核对** — 阶段 G 设置页列表若新增订阅须用 per-task flow |
| mem-039 | 液态玻璃开关 `LocalLiquidGlassEnabled` 须应用根顶层注入；unified 组件只读 CompositionLocal，子树禁止覆盖 provides | **已核对** — 阶段 C/D 改毛玻璃时不得在子树 provides |

### 流程偏好

memory §流程偏好「暂无」— 无条目核对。

### 实现/测试 § 提前预警（Phase 5/6 再详核）

- mem-022 修 AI 速览须先拉 logcat 再改；禁 pending/phase 补丁式双入口 — 阶段 F 须先 logcat 复现
- mem-024 merge preserve 禁 skip/processed 幽灵；queueEmpty 禁 retain；dismiss 仅当 newPending 为空 — 阶段 F
- mem-029 用户列表取消设 `userStopRequested`；能力 disable 不设 — 阶段 G 开关映射
- mem-031 正文 `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口；`ImageBlockView` 禁止分叉 — 阶段 B
- mem-032 worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule` — 阶段 E2/F
- mem-036 `suspend fun` 不自动切 IO 线程；重过滤与 I/O 须 `withContext(Dispatchers.IO)` — 阶段 F
- mem-040 Haze 采样+外层 AGSL 冲突；方案 C 须等官方 `haze-liquidglass` Maven，禁止再引入自研 AGSL — 阶段 C/D
- mem-041 我的习惯全组须 `UnifiedSectionLabel`+`UnifiedCard` — 阶段 G 对齐
- mem-044 UnifiedCircleButton 禁止擅自换 shadow 方案；CircleShape/满圆角 RoundedRect platform shadow 易八边形化 — 阶段 D3 改按钮置灰时不得换 shadow
- mem-045 全屏看图已拆 `ArticleFullscreenGallery*`+锚点注册表+Coordinator；顶栏部分遮挡时 hero 宽度对齐仍 open — 阶段 B 须关注此 open 项
- mem-049 UnifiedMenu 禁止按 Screen 分叉 overlay/anchor；全站同一管线 — 阶段 G 改菜单锚点须用统一管线
- mem-050 可选中 UnifiedTag 按压左上角闪影 open；修须走 InteractiveChipPressPopup 时序/anchor — 阶段 D 不涉 chip，不适用
- mem-051 Dialog/Panel blur/透明度对齐须改 UnifiedGlassSurface 等单点，禁止 Screen 局部 patch — **阶段 C 核心约束**
- mem-053 全屏 hero 进/出须容器四角插值形变（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；禁用全屏层 `graphicsLayer` scale/pivot 替代 — **阶段 B 核心约束**
- mem-054 PhotoView 附加缩放：hero 阶段 `applyHeroPhasePhotoViewFit` 固定 addon=1；最大放大使显示宽度可达屏宽×3 — 阶段 B 保留此行为

## STOP_1 决策回写（已确认）

| ID | 决策 | 选项 |
|----|------|------|
| `stop1-d-change-split` | 单 change `v14703-release`，13 项一个 change | `single-change` |
| `stop1-d-blur-layers` | 移除①页内 Compose BlurEffect 8dp **和**②窗口 FLAG_BLUR_BEHIND 64px，背板毛玻璃完全靠③Haze 实现；遮罩纯暗色 alpha | `remove-both` |
| `stop1-d-ai-cap-layout` | 每能力=一卡片组（5 行连体 First/Middle/Last，组间 UnifiedSectionLabel+16dp） | `card-group-per-capability` |
| `stop1-d-sidebar-color` | 横屏侧栏底板用 `primaryContainer` #F0F7FF/#141E38 作 frosted tint 基色，保留毛玻璃 | `primary-container` |
| `stop1-d-video-symptom` | 现象：已识别为视频+有封面缓存+点击跳浏览器（VideoSource 被解析为 Unsupported） | 用户描述 |
| `stop1-d-topbar-16dp-reveal` | 恢复滚动驱动显隐：重新激活 `LocalFrostedBackplateAlpha` 为动画值，上划 16dp 后底板柔和淡入 | `restore-scroll-reveal` |

## 阶段 A1 视频适配根因分析（基于「已识别+有封面+点击跳浏览器」现象）

### 现象与代码路径矛盾

- 用户现象：diantv.tmtpost.com 视频「已识别为视频块 + 封面缓存 OK + 点击跳浏览器」
- `VideoSourceResolver.resolve()` L100-156：直链正则 `\.(mp4|webm|m3u8|mpd)([?#]|$)` L18 → `..._small.mp4?e=...&token=...` **应**匹配为 `DirectStream(Mp4)`
- `VideoBlockView.kt` L207-268 点击分发：
  - `DirectStream` + `listState!=null` → `InlineDirectStreamContainer`（inline ExoPlayer）L209-217
  - `DirectStream` + `listState==null` → `launchFullscreenActivity`（VideoPlayerActivity）L225-230
  - `Unsupported` → `openExternalVideo` → **跳浏览器** L257-267
- 矛盾：URL 应为 DirectStream，但现象是跳浏览器 → videoSource 实际被解析为 `Unsupported`

### 根因假设（Phase 5 实现时须 logcat 复现确认）

**最可能**：`ArticleContentParser` 从 diantv HTML 抽取的视频 URL **不是** `.mp4` 直链，而是 player 页面 URL（无 .mp4 扩展）或 iframe embed URL（不匹配 GenericIframe 的 `player.xxx.com` / `*.com/embed/*` 模式 L136-138）→ `resolve()` 落到 L155 `Unsupported(Reason.UnknownProvider)` → 跳浏览器。真实 `.mp4?e=...&token=...` 直链由 diantv player JS 动态生成，HTML 静态抽取拿不到。

**次可能**：`<video>` 标签 src 通过 `data-src`/JS 变量赋值，`parseVideoElement`（L840-872）当前只读 `src` 属性，未抽 `data-src`/`data-url`/`poster` 等。

### 改造落点（参考 B 站 `BilibiliPlayInfoResolver.enrich` 模式）

1. **logcat 复现**：抓 `VideoSourceResolver.resolve` 输入 URL + 输出 VideoSource 类型，确认是 Unsupported(UnknownProvider) 还是其他
2. **`ArticleContentParser.parseVideoElement` 增补**（L840-872）：从 `data-src`、`data-url`、`data-video`、`<video>` 子 `<source>` 标签、JS 变量（如 `videoUrl = '...'`）抽取 src
3. **diantv player URL → mp4 直链解析器**（新建 `util/video/DiantvPlayInfoResolver.kt`，参考 `BilibiliPlayInfoResolver.kt` L16-50）：
   - 输入：diantv player 页面 URL 或 embed URL
   - 网络请求该 URL，从响应 HTML/JS 中正则抽取真实 `.mp4?e=...&token=...` 直链
   - 输出： enriched `VideoSource.DirectStream(Mp4, url=真实直链)`
4. **`VideoSourceResolver` 增加 diantv 域名识别**：`diantv.tmtpost.com` / `tmtpost.com/video` / `diantv.tmtpost.com/player` 等 → 走 diantv 解析器路径（标记为 `DiantvEmbed`，类似 `BilibiliEmbed`）
5. **`VideoSource.kt` 新增 `DiantvEmbed` 类型**（L12-109）：含 `originalUrl` + `directStreamUrl`（enrich 后填充）
6. **`VideoBlockView` 增加 `DiantvEmbed` 分支**（L207-268）：点击封面 → `launchFullscreenActivity` 走 `VideoPlayerActivity` + `UnifiedWebVideoPlayer` 或直接 ExoPlayer 播放 enriched 直链（带 token query + Referer `https://www.tmtpost.com/` + 桌面 UA，参考 `ConfigExportImport.kt` L427 tmtpost UA）
7. **`VideoProviderCoverFetcher` 补 diantv 封面**：从 player 页面 HTML 抽取 `poster` 或 og:image
8. **单测**：`VideoSourceResolverTest.kt` 加 diantv player URL → DiantvEmbed 用例 + 直链 → DirectStream 用例

### 与 B 站适配的对照（用户「参考哔哩哔哩适配后效果方式」）

| 环节 | B 站 | diantv（本次） |
|------|------|--------------|
| URL 识别 | `BILIBILI_VIDEO`/`BILIBILI_PLAYER` 正则 | 新增 `DIANTV_PLAYER` 正则 |
| 信息补齐 | `BilibiliPlayInfoResolver.enrich` 补 aid/cid | `DiantvPlayInfoResolver.enrich` 补真实 mp4 直链 |
| 嵌入 URL 构造 | `BilibiliEmbedHelper.buildPlayerPageUrl` | 直接用 enriched 直链（无需构造嵌入页） |
| 播放 | `UnifiedWebVideoPlayer`（WebView + JS） | ExoPlayer inline（直链可直接播，无需 WebView） |
| Header | 桌面 UA + Referer | 同（tmtpost UA 已在 `ConfigExportImport` L427） |

## STOP_2 决策回写（需求修订 · 已确认）

### 阶段 A1 视频适配修订
- **根因验证策略**：先实现 DiantvPlayInfoResolver + 落地代码，再 installDebug 让用户自行验证根因（accept-risk 变体）。Phase 5 实现时仍按 explore-notes 根因假设落地，但保留 logcat 复现步骤以便用户验证。
- **token 过期处理**（must-fix）：`DiantvPlayInfoResolver.enrich` 在点击时**实时**请求 player 页获取新 token URL，**不缓存** enriched 直链。每次点击都重新 enrich。

### 阶段 C2 模糊分层修订（关键）
- **Haze 在独立 VRI 可行性确认**：用户实测 Haze 在独立 VRI（UnifiedPanel/UnifiedDialog）内**能生效但会卡死**；顶栏/底栏背板（非独立 VRI）Haze 能正常实现模糊。
- **决策**：维持 `remove-both`（移除①页内 Compose BlurEffect 8dp 和②窗口 FLAG_BLUR_BEHIND 64px），背板毛玻璃靠③Haze。**但 Phase 5 须解决 Haze 在独立 VRI 内的卡死问题**（可能是 Haze source/effect 在独立窗口的渲染竞争，需调研 Haze 2.0 在 Dialog/BottomSheet VRI 内的正确用法，或改用 RenderEffect blur 作为背板层替代 Haze）。
- **顶栏/底栏**（非独立 VRI）：Haze 正常工作，无需特殊处理。
- **API<31 fallback**：不考虑（minSdk 31）。

### 阶段 D1 顶栏修订
- **16dp 阈值**：accept-risk，立项按 16dp，Phase 6 QA 真机体验验证。
- **横屏双栏显隐**（must-fix 明确）：横屏双栏下**各自栏处理各自滚动**，左列表滚动超 16dp 触发左列表区域顶栏底板显隐，右文章滚动超 16dp 触发右文章区域顶栏底板显隐（即双栏各自独立的底板显隐，非整条顶栏联动）。

### 阶段 D2 输入框修订
- **边界模糊**：accept-risk，对齐 UnifiedButton scrim 0.62/0.45，Phase 6 QA 验证边界可区分性。

### 阶段 E2 后台任务修订
- **电池白名单申请 UI**（must-fix）：新增电池白名单申请 UI 流程（检测未授权时提示用户跳转系统设置授权），提升息屏真运行覆盖率。
- **NPU 后端已知限制**（must-fix 明确）：「真正执行」对 CPU/OpenCL embedding 后端成立；NPU 后端息屏仍受 `OnDeviceNpuBackgroundGate` 限制，记入已知限制（文档 + UI 提示），不强制突破。

### 阶段 F AI 分流速览修订
- **严守 mem-020/021/024**（must-fix）：不止 handoff 顺序固化，Phase 5 实现时严守：
  - mem-020：skip 桶仅 prune existingPending；`listPendingInsightGenerationItems` 候选不得被 skip 过滤
  - mem-021：worker 须 launch 前同步置 batchJob 并原子 claim workQueue
  - mem-024：merge preserve 禁 skip/processed 幽灵；queueEmpty 禁 retain；dismiss 仅当 newPending 为空
- **bump 抑制策略**（must-fix 改设计）：不用固定 5s 窗口，改用「分流空闲 + N 秒内无新文章」判定才放行速览（idle detection），避免速览饥饿。N 的具体值 Phase 3 设计时定（建议 3-5s）。

### 阶段 G AI 能力管理设置页修订
- **DISABLED 切回默认 choice**（must-fix 明确）：开关 DISABLED → 再打开时用**上次关掉前用的运行方式**（记住上次选择），而非 AiCapability 默认 choice 或 CLOUD_ONLY。需 ViewModel 增加持久化「上次 choice」字段。
- **60 行 UX**：accept-risk，60 行可滚动，与当前 12 卡+Spacer 长度相当。

### 优先级
- **全同 P0**：13 项全 P0，不强制排序（accept-risk）。

### 阶段 B 图片动画修订
- **顶栏遮挡 hero open 项**（accept-risk）：本次只修 GIF 圆角过渡，mem-045 顶栏部分遮挡时 hero 宽度对齐 open 项另立后续 change。

### 阶段 C4 面板高度修订
- **min height 规范**（must-fix）：除修复「未撑满拉到 max」外，设 min height 规范（如 200dp 或「内容+把手+标题」最小值），防止短内容面板过矮。Phase 3 设计明确具体值。

## 查阅包

- plan 文件：`/Users/kevincheung/.cursor/plans/1.4.7.03_升级计划_9d365327.plan.md`
- 5 路并行 subagent 调研报告（已并入 plan，详见 plan 各阶段「现状」段）
- graphify query：358 节点（ArticleScreen/VideoBlockView/UnifiedPanel/UnifiedDialog/UnifiedTopBar/UnifiedButton/UnifiedTextField/AdaptiveScaffold/AiCapabilitySettingsScreen/PreVecScheduler/AiInsightBatchScheduler/OnDeviceModelResidencyController/LlmTaskRouter/InferenceService 等全覆盖）
- 项目 memory：`openspec/project-memory.md` 54 条，Phase 1 § 已核对（见上）

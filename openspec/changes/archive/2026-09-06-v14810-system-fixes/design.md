---
surface: android-native
req-deliver-change: v14810-system-fixes
version-bump-authorized: true
visual-preview-enabled: false
---

# Design — v14810-system-fixes

## Context

现状与根因定位见 `explore-notes.md`（六大子系统）；需求动机见 `proposal.md`。关键现状：

- GlobalPanel 走 M3 `ModalBottomSheet`（独立 Dialog window），未覆写 `contentWindowInsets`；面板顶角写死 28dp，仅底两角读系统圆角；弹窗卡片写死 24dp。
- LiveUpdate 文案/icon 统一汇合于 `InferenceService.buildNotification` → `InferenceLiveUpdateNotification.decorate/composeCopy/smallIconRes`；backend 标签回退取 Embedding。
- 资讯缓存三链路（列表 Coil+禁网标志 / 自动缓存 Repository / RSS conditional GET）键与命中判定未统一；导入后 `notifyImportCompleted` 清封面缓存态。
- 详情温度快照只读 `PowerManager.currentThermalStatus`（ColorOS 恒 0）；真实热控口径在 `PowerThermalTelemetry` + `CpuFrequencyCapProbe` + `InferenceThermalGovernor`。
- 菜单 `LocalUnifiedMenuItemActivation` 对所有项默认 `closeMenuThen`；松手 `hitTest(lastPos)` 必 activate。
- 横屏开关存 `force_candybar_landscape_ui`，release 被 `MainActivity` 的 `DEBUG &&` 清零。

## Goals / Non-Goals

**Goals:**

- 五段子系统契约化修复：LiveUpdate 装配契约、缓存命中契约（读写两侧同一张）、系统圆角公共组件、菜单交互契约、热控口径入快照。
- 设置治理：四功能 debug-only、横屏 release 化 +「界面显示」组。
- 架构/持久层治理文档 + 已定位热点修复（不降视觉/动效）。
- 版本 1.4.8.10 / 14810 + README/UPGRADE。

**Non-Goals:**

- 不重构导航为 NavHost；不动 Backdrop 采样架构（mem-003/092/194/198）。
- 不做 HDR/Live 角标体系改动。
- 不为 ANR/掉帧砍任何视觉与动效（mem-076）。
- 清偿仅限「Screen 直读 AppContainer」既有违规；进程门控三豁免（`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`）保持不动。

## Decisions

### D1 LiveUpdate 装配契约（bug1、bug4、优化4）

- **阶段链（审计修正）**：画像前台卡路径 `reportToInferenceTaskList=false`，**不经** `OnDeviceTaskQueue` worker；两条路径（前台 `ForegroundTaskExecutor.awaitTurn` / 队列 worker）都停在「加载模型中」。修法：① `ensureEngineLoaded` 的「加载模型中」仅在当前无业务阶段时写入，不得覆写 Runner 已推进的阶段；② 首轮 `generateWithTimeout`/`generateOnDeviceWithEmptyShellRecovery` 开始前补报「生成中」，**但仅当当前阶段仍是「加载模型中」/空时才补**（不得冲掉「分段摘要中/合并摘要中/分类中」等细阶段）；③ 补「缓冲中」覆写路径的同样守卫。
- **icon**：`InferenceBackendLabels.notificationBackendLabel` 对主 LLM 任务优先任务实际 pipeline，并补 `getLastLoadBackend` 兜底；仅纯 Embedding 任务才用 Embedding backend。
- **文案**：`composeCopy` 标题固定能力名；副标题只放阶段+进度+backend；title==text 同词时副标题回落为阶段/进度而非同词。预向量化刷新传入 `taskType`。
- **权限**：`isPromotedNotificationsGranted` 改为「能力导向」——以 `canPostPromotedNotifications()` 为主信号；权限弹窗回调 + ON_RESUME 双刷；未授权引导先尝试 ColorOS 流体云直达 intent（按用户决策：先 C 后 A），不可解析回落文案+通知设置。
- 备选：保持权限位 OR 判定——否决，ColorOS 弹窗不授 promoted 权限，状态会错。

### D2 系统圆角公共组件（bug7、优化8）

- 新增 `ui/unified/SystemDisplayCorners.kt`：`rememberSystemDisplayCornerRadii()` 读四角 `RoundedCorner`（API 31+），API≤30 回落默认（**用户已决：面板与弹窗统一 24dp**）；以 `LocalConfiguration` + `OnGlobalLayout`/insets 监听配置变化重读（折叠屏跨屏）。
- 面板：顶角改读系统（直板机四角、大屏上两角）；窄面板底角保持直角（用户已决 keep-square）。
- 弹窗：背板四角接同一组件，替换 24dp 写死。
- 备选：各组件自读——否决，正式用户要求抽公共组件。

### D3 面板沉浸（bug2）

- `UnifiedPanel` 的 `ModalBottomSheet` 显式覆写 `contentWindowInsets`（m3 1.4.0 下该参数为 lambda 形式 `@Composable (WindowInsets) -> WindowInsets`，返回 `WindowInsets(0)`，内容区自行按需 `navigationBarsPadding`）；面板所在 Dialog window 对齐 edge-to-edge（m3 1.4.0 decorFits 已是 no-op，实际靠 sheet 的 insets 配置）；`rememberUnifiedPanelScrollableMaxHeight` 与底部 padding 纳入 navigationBars/ime。
- 备选：全窗统一 imePadding——否决，面板场景各异，收口在 UnifiedPanel 内部。

### D4 菜单交互（bug8、优化9）

- `UnifiedMenuItem` 增加 `keepOpenOnClick`（默认 false）；`LocalUnifiedMenuItemActivation` 对 keepOpen 项只执行 action 不 dismiss；多选调用方（首页筛选、推理任务筛选）逐项标注。收起路径：点外部/返回键（用户已决）。
- 误触：panel pointer tracker 记录按下点位移，超过 `touchSlop` 或 scroll 容器消费了手势 → 松手不 activate；不改任何边距/行高（mem-004）。
- 备选：多选菜单加「完成」钮——用户已选点外部收起。

### D5 缓存命中契约（bug5、bug6）

- 单一契约：**Repository 命中 → 同步 warm Coil disk → 展示禁网**；`FeedCoverLoadCoordinator.resolveCoverModelAsync` 消除 warm 竞态（命中路径同步化，但 warm 读盘不得落在主线程）。
- **先拆双语义**：`notifyRepositoryCoverWarmed` 目前混用「网络成功」与「仓库命中」两种语义，契约落地前先拆清。
- 导入（审计证伪修正）：`notifyImportCompleted` 实际只清失败 URL（非 blanket 清）；真正问题是 ① 导入写入键与读取键对齐（`image_cache_data` 落盘即登记命中）；② `backfillCoverImagesForFavorites` 先 `exists` 再下载（当前 `!exists` 强制下载 + 无图抓 og:image）。
- 自动缓存（审计证伪修正）：改设置**有**调度（`applyMode` → `schedule`），但被 90s `MIN_SCHEDULE_INTERVAL` 节流；导入只写 mode 无调度属实。修法：缩短调度链（首前台 7s、60s/90s 节流、2.5s debounce 合并优化）+ `setMode`/导入完成立即 `schedule(force)`（force 须联动限流，不得击穿并发/热控）；`isFullText` 文章离线预取媒体（**用户已决**：预取，但机身热/资源紧张时自动跳过，且不得对界面滑动掉帧、页面跳转响应延迟、端侧模型推理任务产生负面影响——须接入 `ResourcePressureState` 热档与 `NativeInferenceContentionPolicy` 让路）；`awaitUiPerformanceWindowClear` 只让路主线程合成，不阻塞后台 IO 预取。
- 正文：统一 `blockVersion≥6` 门槛（注意现存 v4/v6 分叉），旧版本走迁移而非直接 miss。
- 备选：展示侧全量禁网——否决，无缓存的新资讯仍需联网。

### D6 热控口径入快照（bug3）

- `captureInferenceExecutionRuntimeSnapshot` 增写 `battTempC`/`cpuCapRatio`/`thermalTier`（复用 `PowerThermalTelemetry` + `CpuFrequencyCapProbe` + `InferenceThermalGovernor` 同源）；采集点移到 `taskCompleted` 同步点；`InferenceTaskExecutionLogCapture` 在完成时追加 thermal 摘要行；`InferenceDiskLog.RELEVANT_TAGS` 补 thermal 标签，debug 导出联动。

### D7 时间轴（优化2、3）

- 图例：`BoxWithConstraints` 按可用宽度估算每行阶段数，多行 `Row` 分段；条形保持一段；图例多行时与条形间距保持既有 8dp 节奏。
- 颜色（拍板）：扩展调色板至 12 色（在既有 5 色基础上按 Material 色阶扩展）**并且**按 `stageId` 稳定映射（哈希取模调色板），失败档保留 error 色；消除统一灰。

### D8 不感兴趣与画像（优化1、5）

- `NotInterestedVectorTextBuilder`：SUBJECT/FORMAT 不再写入 `feedItem.source`；段空回落正文（不含 source）。
- 弹窗：类型/备注可任意组合含全空；全空 → 正文默认整理（用户已决）；`confirmNotInterested` 去掉空集 early return。
- 历史清理：升级后一次性任务——扫 `AiUserProfile.notInterestedThemes` 剔除匹配 RSS 订阅名列表的项；NI 向量库中 source 混入的条目标记 pending 重建；手动输入 == RSS 源名 → 保留（用户输入优先）。
- `AiProfileNotInterestedFeatures`：`userAnnotatedThemes` 剔除 source。

### D9 设置治理（优化6、7）

- 新增 `FeatureFlags.showResearchTools = BuildConfig.DEBUG`，统一门控四功能全部入口（设置 Tab/L2/overlay/主题页胶囊/文章菜单）；老数据不动。
- 横屏：`MainActivity` 去掉 `DEBUG &&`；开关移入 HDR 同组，组标签「界面显示」；`DebugAdaptiveSettingsDataStore` 键保留（免迁移），KDoc 更新。

### D10 架构与持久层治理（架构1、2）

- 交付 `openspec/changes/v14810-system-fixes/docs/arch-governance-14810.md` + `openspec/changes/v14810-system-fixes/docs/persistence-governance-14810.md`（统一落 change 目录 docs/）：分层图、耦合点、热点清单逐项处置。
- 热点修复（本 change 内）：Factory `runBlocking` 冷路径改挂起 + 首帧后补；每卡片 `observe(link)` 订阅收敛为 VM 切片；`getArticleBlockCacheMap()` 全扫移出批量任务首帧路径；清理数据页新增独立「不感兴趣数据」清理卡片（NI 向量库保持独立，不并入普通 feed prune——删资讯不得影响画像数据，用户本轮明示）；治理文档写明 AI 结果目录（仅「清除数据」才清）与系统「清除缓存」（碰不到 filesDir）的语义边界。
- 量化验收（STOP_2 决策）：① 冷启动到首帧可交互时间不劣于 1.4.8.09 基线；② 资讯列表快速滑动无肉眼可见掉帧（真机手动 QA 对照）；③ 打开文章转场 340ms 内无白屏/卡顿；④ 既有回归单测全绿 + 新增契约单测全绿。

### D11 清偿 Screen 直读 AppContainer（用户本轮明示覆盖原 Non-Goal）

- **范围**：`HomeScreen`（readLater 分流同步等）、`ArticleScreen`（feedRepository/imageCache/topicClassification 等）、`DataCleanupViewModel` 内嵌 Screen 文件等 explore 列出的全部既有违规点；三条进程门控豁免不动。
- **策略（风险规避）**：
  1. **逐页独立 task**：每页一个 task，先补/扩该页 ViewModel 切片，再改 Screen 订阅，最后跑该页守卫测试 + 全量守卫套；一页出问题不影响其他页。
  2. **守卫测试先行**：`HomeScreenSubscriptionGuardTest` / `SettingsScreenNoAppContainerGuardTest` 保持绿；清偿后违规清单应为空——以守卫断言为完成标准。
  3. **行为等价**：只改数据来源路径（AppContainer 直读 → 本页 VM 切片），不改任何 UI 表现、时序与状态语义；每页附「改动前/后数据来源对照」进 implementation-retrospective。
  4. **关联性梳理**：架构治理文档中给出每页「Screen ↔ VM ↔ DataStore/Repository」依赖图，清偿逐页对照执行，禁止连带重构无关代码。
- 备选：本 change 不清偿只登记——用户已否决（本轮明示要清偿）。

## Risks / Trade-offs

- 缓存契约改动回归封面/正文显示 → 分层单测（命中/禁网/导入/旧版本迁移）+ 真机 QA 清单（含 mem-009 封面 QA 流程）。
- 面板 insets 改动影响所有 GlobalPanel 页面 → 收口 UnifiedPanel 单点；回归各面板（标签选择/隐藏标签/资讯选择等）。
- 菜单 keepOpen 影响单选场景 → 默认 false，仅多选调方开启；回归单选 dismiss 路径。
- 横屏 release 化暴露未适配布局 → 开关默认关；回归旋转三铁律（mem-105/112/107）。
- 历史清理误删用户手动输入 → 「手动输入优先」白名单规则 + 清理只剔精确匹配 RSS 订阅名列表的项。
- 架构热点修复引入新回归 → 每项热点独立 task + 对应回归单测；禁止连带重构。

## Migration Plan

- 版本：versionName 1.4.8.10 / versionCode 14810。
- 数据迁移：不感兴趣历史清理挂 `LightSpotMigrationFactory` 一次性任务（幂等，带完成标记）；无存储格式breaking 变化。
- 回滚策略：本 change 全部增量；如单项出问题按 task 粒度回退（须用户授权）。

## Open Questions

无（STOP_1/STOP_2 决策已全部闭环）。

## 统一审计报告

> 分支：req/v14810-system-fixes | 更新：2026-09-05T16:00:00+08:00

### 一句话结论

方案四路审计（一致性/工程可行性/根因复核/界面规格）后修正 2 处证伪、补齐 3 个缺口、4 处矛盾，当前可实施；剩 4 个小决策待用户拍板。

### 规格真改动

18 个 capability 共 33 条 ADDED Requirements（无 MODIFIED/REMOVED/RENAMED）；`openspec validate --strict` 通过。

### 阶段状态（表）

| 阶段 | 状态 | 要点 |
|---|---|---|
| 0B 代码健康 | DONE | debug+release Kotlin 编译 BUILD SUCCESSFUL（基线干净） |
| 1 一致性 | DONE_WITH_CONCERNS | 19+2 项全有落点；3 严重缺口（调度链延迟无落点/9.1 锚点/治理文档路径）已修 |
| 2B-a 界面文字 | DONE_WITH_CONCERNS | 无铁律冲突；5 份规格补了内容（文案契约/卡片形式/回落值/色板/组内顺序） |
| 3 工程 | DONE_WITH_CONCERNS | D1–D6 方向均成立；m3 1.4.0 insets lambda、双语义拆分、补报条件化已修入方案 |
| 4 根因 | DONE | 8 bug：6 证实、2 部分证伪（bug5②、bug6 改设置）已修正；bug4 平台行为待真机 |

### 你已确认的决定

架构全包 / 全空走正文默认 / 点外部收起 / 窄面板底角直角 / 流体云先直达后回落 / 清偿违规 / NI 向量库独立+独立清理卡片 / 安卓手机 / 不出效果图。

### 待你决定

1. isFullText 文章离线预取媒体 vs 防发热
2. 圆角老系统回落值（面板 28dp / 弹窗 24dp）
3. 「界面显示」组内顺序（HDR 上、横屏下）
4. 时间轴色板（12 色扩展 + stageId 稳定映射）

### 专业修改摘要

D1 阶段链改条件化补报 + 双路径修正 + icon 兜底；D3 改 m3 1.4.0 lambda 写法；D5 删 blanket 清误述、补双语义拆分与限流；D7 色板拍板；tasks 补 5.5、调度链缩短入 5.4、9.1/9.2 路径锚定；explore-notes 加废止标注。

### 明确不做（NOT in scope）

NavHost 重构 / Backdrop 采样架构改动 / HDR 角标体系 / 降视觉降动效 / 进程门控三豁免改动 / Figma。

**VERDICT:** 可实施（4 项小决策拍板后）

**Memory 合规：PASS**（mem-076/004/077/011/090/154/105/112/231/083/005 等均在方案中显式遵守）

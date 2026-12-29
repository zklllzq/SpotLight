---
type: Explore Notes
title: Explore — v14810-system-fixes
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-05T23:30:00+08:00
change: v14810-system-fixes
---

# Explore — v14810-system-fixes（1.4.8.10 系统性修复与优化）

- `investigator: used`（大仓 >>150 源码文件；以 6 路并行 explore subagent 按域定位，结论已并入本笔记）
- `graphify_bootstrap: exists`（`graphify-out/graph.json` 36MB 已存在，直接 query；确认 UnifiedPanel/UnifiedMenu/UnifiedDialog、AiAppPreferencesDataStore、「不感兴趣向量整理」等锚点）

## 历史记忆核对

| mem | 结论 | 对本 change 的意义 |
|---|---|---|
| mem-003/092/194/198（方案 C / Backdrop 策略 / 禁嵌套建源） | 已核对 | 面板/弹窗圆角与沉浸改动不得动 Backdrop 采样架构；禁加回 Haze |
| mem-076/087/098（ANR 禁降视觉/需回归单测） | 已核对 | 架构优化（滑动掉帧）只能架构正修；改动须配 *RegressionTest |
| mem-186/183/164/179（底栏岛堆叠/岛自实现） | 已核对 | 面板沉浸改动不得影响底栏岛兄弟叠放结构 |
| mem-077/001/100/095/148（弹窗宽度/渐隐/嵌套采样/自采/ModulateAlpha） | 已核对 | 弹窗背板圆角抽取公共组件时不得改宽度规则与采样链 |
| mem-004/079/086（chip 边距铁律/统一 chrome） | 已核对 | 菜单误触修复不得改边距/行高挑空间 |
| mem-010/034/141/132/062（LLM 质量/争用/驻留/mmap/看门狗） | 已核对 | AI 画像 phase 修复不得缩输入、不得绕过 NativeInferenceContentionPolicy |
| mem-105/112/107（旋转冻结/顶栏闪/共享 LazyListState） | 已核对 | 横屏开关 release 化须回归旋转过渡 |
| mem-011/090/154（feed 缓存污染/二次冷启动/Coil↔prune 分叉） | 已核对 | 资讯缓存治理须对齐 CoilCacheCleaner 与 FeedCachePrunePolicy |
| mem-115/170/173/193/196/160/167/174（HDR/Live 角标体系） | 已核对 | HDR 开关挪组「界面显示」不影响角标采样链 |
| mem-159（Slider 自采闪退） | 不适用（本 change 不动 Slider） | — |
| mem-180/188/181/042（流程铁律） | 已核对 | Phase 7 全量会话学习；冲突先 Ask；回滚须授权 |

## 需求分析报告：1.4.8.10 系统性修复与优化

### 1. 问题定义

- **核心问题**：19 项诉求 = 8 bug + 9 体验优化 + 2 架构治理，横跨五大子系统：① LiveUpdate/推理状态链 ② 统一组件（面板/弹窗/菜单）系统适配 ③ 资讯缓存三链路分叉 ④ 推理详情可观测性 ⑤ 设置页功能治理；外加业务架构与持久层梳理。
- **来源**：用户真机反馈（ColorOS 流体云、折叠屏/平板、直板机）。
- **紧迫性**：缓存联网与 LiveUpdate 卡「加载模型中」直接影响每日常用路径；圆角/小白条影响系统级观感。

### 2. 利益相关方

| 方 | 诉求/痛点 |
|---|---|
| 核心用户（读者） | 有缓存不转圈、自动缓存说到做到、面板贴合系统 |
| 重度 AI 用户 | 画像/LiveUpdate 状态真实、时间轴可读 |
| 开发者（用户本人） | 温度日志可信、debug 导出完整、回归可控 |

### 3. 约束

- 规则铁律：ANR 禁降视觉/动效；chip 边距冻结；弹窗宽度禁拉满；设置卡行 UnifiedCardRow；Screen 禁直读 AppContainer；版本号 1.4.8.10 已明示可 bump。
- Mobile：仅 installDebug + manual-qa；禁 androidTest。
- 架构优化两项范围极大，须界定「本 change 做多少」。

### 4. 风险

| 风险 | 可能性×影响 | 应对 |
|---|---|---|
| 缓存三链路统一改动回归列表/封面显示 | 中×高 | 分层契约 + 单测 + 真机 QA 清单 |
| 面板 insets 改动影响所有 GlobalPanel 页面 | 中×高 | 统一收口 UnifiedPanel，回归各面板 |
| 菜单 keepOpen 改动影响单选场景 | 低×中 | 参数默认收起，多选显式 keepOpen |
| 横屏 release 化暴露未适配布局 | 中×中 | 开关默认关，真机回归 |
| 架构治理范围失控 | 高×高 | STOP_1 待决策界定范围 |

### 5. 建议方向（产品策略）

1. **按子系统分包实施**（建议）：五大子系统各自成任务组，组内 TDD，组间以契约（缓存命中契约、LiveUpdate 装配契约、圆角公共组件）解耦。
2. 先 bug 后优化：先修影响日常路径的 8 个 bug，再做体验优化，最后架构治理。
3. 架构治理单独立项：2 项架构优化拆为独立 change，本 change 只交付梳理文档。

### 6. 待确认问题

见 STOP_1 待决策项。

---

## 探索结论（按子系统 · 精炼）

### A. LiveUpdate / 推理状态链（bug1、bug4、优化4）

- 阶段文案流：`AiProfileRunner.updatePhase` → `InferenceTaskCoordinator` → 卡片 `InferenceTaskListScreen.kt:1365` 与 `InferenceService` LiveUpdate 同源读 `InferenceTaskState.phase`。
- **bug1 根因假设**：画像端侧路径经 `OnDeviceTaskQueue` worker，`ensureTurnOrHeld("准备中")` + `ensureEngineLoaded` 的 `reportPhase("加载模型中")` 覆写 Runner 阶段；`generateWithTimeout` 首轮不报「生成中」→ 全程停「加载模型中」。icon：`InferenceBackendLabels.notificationBackendLabel` 回退取 Embedding backend（OpenCL）→ 错 icon。
- **bug4 根因假设**：系统弹窗只批 `POST_NOTIFICATIONS`；`POST_PROMOTED_NOTIFICATIONS`/`canPostPromotedNotifications()` 未过；`MainActivity.notificationPermissionLauncher` 回调为空不刷新；ColorOS 流体云为 OEM 独立开关。
- **优化4 根因**：预向量化不经 coordinator，`composeCopy` 在 taskType 空、message 短且与 title 同词时副标题回退同词 → 标题=副标题=「预向量化」。
- LiveUpdate 装配总表已定位：统一汇合 `InferenceService.buildNotification` → `InferenceLiveUpdateNotification.decorate/composeCopy/smallIconRes`。

### B. 统一组件系统适配（bug2、bug7、bug8、优化8、优化9）

- **bug2**：Activity 已 edge-to-edge，但 GlobalPanel 走 M3 `ModalBottomSheet`（独立 Dialog window），未覆写 `contentWindowInsets`，面板代码无 `navigationBarsPadding` → 停在小白条上方。
- **bug7**：顶角写死 28dp（`UnifiedGlassSurface.kt:559`）；仅底两角 API31+ 读 `getRoundedCorner(BOTTOM_*)`；未读 TOP_*；窄面板底角强制 0。
- **bug8**：`LocalUnifiedMenuItemActivation` 对所有 `UnifiedMenuItem` 默认 `closeMenuThen`（dismiss 320ms 后 action），无 keepOpen 参数；多选调用方：首页筛选、推理任务列表筛选。
- **优化8**：弹窗卡片写死 24dp；系统圆角读取仅 Panel 底角一处，无公共组件。
- **优化9**：菜单面板级 pointer tracker 松手 `hitTest(lastPos)` 必 activate，`touchSlop` 只开 glow 不抑制选择 → 滚动结束落指即误选。

### C. 资讯缓存（bug5、bug6）

- 三链路分叉：列表展示走「Coil http + FeedCoverLoadCoordinator 禁网标志」；自动缓存走「Engine/AutoCache prefetch + ImageCacheRepository」；RSS 刷新走「conditional GET」。键与命中判定未统一。
- **bug5 根因假设**：① 封面 Repository 有字节但 Coil 未 warm 的竞态窗口仍联网；② 导入后 `notifyImportCompleted` blanket 清 `repositoryCachedUrls`/L1；③ backfill 对 `!exists(url)` 强制下载/抓 og:image；④ 正文 miss 门槛 blockVersion<6。
- **bug6 根因假设**：调度链延迟叠加（首前台 7s + 节流 60s/90s + debounce 2.5s）+ `awaitUiPerformanceWindowClear` 阻塞 + `isFullText` 跳过媒体预取 + 导入/改设置不触发立即调度。
- 缓存层总表已落（14 层：feed JSON / 正文块 / sidecar / 向量库×2 / Coil / 译文 / 快照 / 设置等）。

### D. 推理详情（bug3、优化2、优化3）

- **bug3**：详情快照只读 `PowerManager.currentThermalStatus`（ColorOS 恒 0）；真正热控口径（电池温度 `PowerThermalTelemetry` + 限频 `CpuFrequencyCapProbe` + `InferenceThermalGovernor`）未写入快照/报表；任务日志不含 thermal 标签。
- **优化2**：`SegmentedTimelineBar` 图例单行 Row 等分，无按宽度分行逻辑。
- **优化3**：颜色池 5–6 色，≥6 段统一灰 `#9E9E9E`；阶段枚举全集已盘点（云端 7 + 端侧基础设施 7 + MNN 3 + 摘要 3 + 预向量化 + TTS + 播客 + OpenCL 编译 + 画像等）。

### E. 设置与向量治理（优化1、5、6、7）

- **优化1**：RSS 源混入路径：`NotInterestedVectorTextBuilder.kt:70-76`（SUBJECT）、`:92-100`（FORMAT 兜底）、`AiProfileNotInterestedFeatures.kt:187-188`（画像 themes）。历史数据：NI 向量 SQLite + 画像 DataStore 需清理/重 encode。
- **优化5**：弹窗强制至少选一项（`NotInterestedConfirmDialog.kt:32-33`）；空 types 在 `confirmNotInterested` early return；需支持二选一/二选二/不选走默认。
- **优化6**：四功能入口已列总表（设置 Tab、L2、竖屏 overlay、主题页胶囊、文章菜单），均无 DEBUG 门控；现有 debug 判定 = `BuildConfig.DEBUG`。
- **优化7**：横屏开关存 `force_candybar_landscape_ui`，release 被 `MainActivity.kt:605` 的 `DEBUG &&` 清零；HDR 组标签现「视觉效果」需改「界面显示」。

### F. 架构与持久层现状（架构1、2）

- 无 NavHost：Tab + openSubPage 字符串 + 文章 overlay + ChildPane 栈；`AppContainer` 50+ 文件直读；`HomeScreen`/`ArticleScreen` 存在 Screen 直读 AppContainer 的已知违规。
- 持久层：Room 已迁出（仅迁移残留）；主存储 = Preferences DataStore×41 + JSON 分片 + 2×SQLite 向量库 + 文件目录；清理联动链已梳理。
- 跳转/滑动可疑热点 20+ 处已列（含 Factory runBlocking、openArticle 保护窗、Home 快照 blit、每卡片 Flow 订阅等）。

## 未决问题（待 STOP_1 决策）

1. 架构优化两项的范围：本 change 全包 / 只交付梳理+热点修复 / 拆独立 change。
2. 不感兴趣弹窗「都不选」时的默认策略。
3. 菜单多选 keepOpen 后的收起交互（点外部/完成钮/再次点击）。
4. 面板圆角：窄面板（非全宽）底角是否跟随系统。
5. LiveUpdate 权限：ColorOS 流体云 OEM 开关的引导方式（文案/跳转）。

## 审计修正（Phase 4 根因复核，废止旧表述）

- ~~bug5 假设②「导入后 `notifyImportCompleted` blanket 清封面缓存态」~~ **证伪**：实际只清失败 URL；真正问题是导入写入键与读取键对齐 + backfill 强制下载。
- ~~bug6「改设置不触发调度」~~ **证伪**：`applyMode` 有调度，被 90s 节流延迟；「导入不触发」属实。
- bug1 细节修正：画像前台卡路径不经 `OnDeviceTaskQueue` worker；前台/队列两条路径都停在「加载模型中」。
- bug4「弹窗只授通知不授 promoted」为平台行为推断，待真机确认；「回调为空」已证实。

## 拟写入文件

不写方案文件（探索结论仅留本笔记；方案在 Phase 3 产出）。

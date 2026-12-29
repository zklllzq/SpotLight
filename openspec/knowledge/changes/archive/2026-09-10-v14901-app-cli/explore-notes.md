---
type: Explore Notes
title: Explore — v14901-app-cli
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-09-09T11:45:00+08:00
change: v14901-app-cli
---

# Explore — v14901-app-cli（应用命令行化 1.4.9.01）

- `investigator: used`（大仓 7109 个 tracked 源码文件 >>150；4 路并行 explore 按域定位：拆除面 / 排队选材 / 导航手势 / 观察环境；结论已并入。仓内无独立 cavecrew-investigator skill，与 v14810 同用 Task explore。）
- `graphify_bootstrap: exists`（`graphify-out/graph.json` 约 37MB 已存在，跳过 bootstrap；query 收敛到 AutoTestRunner 社区 93、OnDeviceTaskQueue+DailySourceItemSelector、DebugSessionDiskLog+ScreenStateMonitor+InferenceExecutionReport。）

版本：用户已明示 `versionName 1.4.9.01` / `versionCode 14901`。存储无用户数据格式变更 → 实现期登记 `14901` + `noStorageChanges = true`。

## 历史记忆核对

| mem | 结论 | 对本 change 的意义 |
|---|---|---|
| mem-003/092/194/198/186/193/199（方案 C / Backdrop 角色不可合并 / 岛兄弟叠放 / SkipNested / 进出场都要录） | 已核对 | `observe.runtime` 只读 role/Backdrop 是否非空；禁为采集关源、合并 LayerBackdrop、只给可见前台建源 |
| mem-076/087/098/141（ANR 禁降视觉 / 须回归单测 / 驻留不得借机降视觉） | 已核对 | 采集与接线不得 tint-only、拆形变、关 Backdrop；须保留 ANR 四件套回归 |
| mem-159（Slider 自采闪退） | 已核对 | 设置页滑条命令不得给轨道挂自采 Backdrop |
| mem-173/196/115/170/174/167/160（视频无 HDR 角标 / 角标就地画 / 验证页内嵌样本 / Live+HDR 同开 / 槽位禁冻） | 已核对 | runtime HDR 须分全局 colorMode vs 局部 HdrLayer；验收 HDR 仍走验证页静图，不把资讯流偶发当绿 |
| mem-081（面板拖拽禁关 lens） | 已核对 | 面板命令全程保持玻璃；采集失败就报失败 |
| mem-010（禁缩短 LLM 正文换性能） | 已核对 | 禁止再搬 `AUTOTEST_MAX_SUMMARY_BODY_CHARS=3500` |
| mem-034/017/138（争用单一来源 / 前台租约 / 端侧同时 1 路生成） | 已核对 | CLI 必须 follow Coordinator+Executor+Queue+Router；禁直调 MnnNative |
| mem-132/062（mmap 禁触页 / 看门狗清 encode 锁） | 已核对 | 本 change 不改端侧算法；不旁路这些路径 |
| mem-205（forced 只留 0/1/2） | 已核对 | 拆 AutotestConfigurator 后，档位命令仍只允许 0 自动 / 1 OpenCL / 2 CPU |
| mem-011/090/154（Feed 筛选缓存污染 / 二次冷启动 / Coil↔prune） | 已核对 | 选材只用 `getCachedOnly` + DailySourceItemSelector；不另造夹具、不写筛选进异步分区缓存 |
| mem-058（DisplayCopyGateway 唯一入口） | 已核对 | `observe.ui` 读 Gateway/sidecar，禁裸 raw Text |
| mem-117（主窗 SDR，HDR 局部） | 已核对 | runtime 禁止把 MainActivity 整窗伪装成全局 HDR |
| mem-189（列表滚动唯一入口 ProvideUnifiedListScroll） | 已核对 | 滑动命令走 ListScrollSession，禁 `scrollToItem` 冒充滑过 |
| mem-218/219（息屏广播 EXPORTED / 1px 保活浮层） | 已核对 | `observe.env` 读真实 ScreenStateMonitor；禁假写 screenInteractive；不拆保活浮层 |
| mem-231（Screen 禁直读 AppContainer） | 已核对 | CLI 适配器可在 Activity/debug；Screen 仍只订本页 VM |
| mem-042/180/188/181（禁擅自回滚 / Phase7 整段会话 / 每条指令 G-MEM / 记忆冲突先问） | 已核对 | 流程遵守；见下「冲突项」 |
| mem-176（四支柱 bump 门禁） | 不适用 | 本版接 CLI 不改岛/HDR 标/Live 配方 |

**冲突项（须 STOP_1 拍板，未擅自执行）**：立项要求「经文章菜单入队生成洞察」；现码 `ArticleScreen` 菜单只 `getArticleInsight` 读缓存，生成只走首页 `scheduleAiInsightForFeedItems` → `AiInsightBatchScheduler`。

---

## 需求分析报告：应用命令行化（1.4.9.01）

### 1. 问题定义

- **核心问题**：真机、真内容自动化现在靠进程内 AI 剧本（`AutoTestRunner`），自己抽缓存、截正文、硬编码源/标签、直调 Router/Queue，测不到「按钮有没有、转场有没有、排队有没有坏」；宿主还靠 LauncherActivity + `autotest-ai.sh`。需要改成：命令从目录直接打到与手指同一条界面入口，每步同步拿走日志 / 界面呈现 / 缓存落盘 / 运行时（耗时、掉帧、玻璃、HDR），AI 走真实缓存与现有排队，并拆掉整套 autotest。
- **来源**：用户书面需求 + 已迭代计划（混合执行、一次接完全部用户操作、禁赋值瞬移、禁读屏慢点）。
- **紧迫性**：不拆剧本则新 CLI 会与强制端侧 / 停预向量化继续污染产品分流。

### 2. 利益相关方

| 方 | 诉求/痛点 |
|---|---|
| 核心用户（读者） | 不被测试通道改分流、停预向量化或截断正文 |
| 开发者（本人 / Agent） | 目录发令立刻点到控件；回包四件套缺一不报绿；能读推理详情与排队异常 |
| 后续改产品的人 | 增删改页面/功能/交互/视觉必须同步命令目录，否则自动化盲区 |

### 3. 约束

- 仅 Debug 包 `com.xmankevin.lightspot.debug`；Release 不打包 socket/WarmActivity/FrameMetrics。
- 禁仪器化测试；真机只装 debug 主应用。
- 手势效果与真手指一致；禁 `selectedTab=` / `openSubPage=` 当实现；禁 dump→思考→tap。
- AI：全文、现有选材器、用户入口、follow 排队；禁 AutotestSession / setAutotestSuppress。
- 采集不得关 Backdrop / 形变 / 缩短动效；logcat 一次 `-b all`，禁 `--uid`/`--pid`/首轮 `-T`。
- 锁屏有密码不破解解锁。版本号已授权 bump。

### 4. 风险

| 风险 | 可能性×影响 | 应对思路 |
|---|---|---|
| 一次接完全部 VM/L2/面板/菜单，范围失控 | 高×高 | 目录分组接线；未登记不得装能测；双向守卫红灯 |
| 冷启动 Facade 未登记就空执行 | 中×高 | WarmActivity 等到首页可点；超时失败写清 |
| 为「帧数好看」关玻璃/形变 | 中×高 | 铁律 + 回归单测；采集失败就失败 |
| 误把 QA 开文 / 直调 Router 当 CLI 正路 | 中×高 | 源码守卫禁赋值瞬移、禁 MnnNative |
| 配置导出当推理日志 | 中×中 | 读 `executionLogLines` sidecar，不用 `exportRecordsForConfig` |
| 后台 Daemon 擅自拉回前台 | 低×中 | 除非命令就是回前台 |

### 5. 建议方向（产品策略）

1. **目录手势 + 同窗观察（建议）**：一条目录命令 = 一次用户手势；回包绑定四件套（及 AI 的 inference/queue、切前后台的 env）。用机器速度打人手效果。
2. **先平台后分批接线**：先总线/观察/拆旧剧本，命令分多版接。本版用户已要求一次接完，此方向仅作对照，不默认采用。
3. **读屏再点**：宿主看界面再想再点。已否决（慢、且测不到「目录是否覆盖」）。

### 6. 待确认问题

1. 文章里生成洞察：走首页现有批量入口，还是也要在文章菜单加生成？
2. 冷启动等到「首页能点」就可以发命令，还是还要等毛玻璃采好？
3. 连续两步（例如先到设置再进 RSS）是一条记录还是每步各记一条？
4. 这次产品形态是否就是手机 App（无网页）？
5. 方案草稿是否现在就写成文件，还是先留在探索笔记？

---

## 探索结论（精炼）

### A. 必须拆掉的剧本通道

- 包 `autotest`：Runner / Configurator / Session / StateRecovery / Receiver / LauncherActivity / 单测。
- 钩子：`MainActivity.handleRunAutotestIntent`、`LightSpotApp` Recovery、`LlmTaskRouter.shouldForceOnDevice`、`PreVecRunModeGate.setAutotestSuppress`、`OnDeviceLlmDataStore` 的 `autotest_*`（含从未写入的 `autotest_saved_forced_level`）。
- 脚本：`autotest-ai.sh`、两条播客脚本、`run_tts_autotest_and_analyze.sh`；规则 `autotest.mdc` + development-defaults 第 5 条。
- Runner 现状：13 项直调、摘要截到 3500 字、硬编码 IT之家/钛媒体/爱范儿/Ars/「AI科技财经」、无界面。
- **不原样搬 configure**：测某分流应经设置页能力行改 `ModelChoice`/`forced`（0/1/2），再触发生成。

### B. 手势必须打到的入口（禁赋值瞬移）

- 底栏：须复刻 `UnifiedAdaptiveTabBar.onItemSelected` 全链（portrait reset / snapFinalize / NavigationPerfBooster），不能只写 `selectedTab =`；`onSelectedTabChange` 有的路径本身就是赋值，CLI 不得只走这条瘦路径。
- 设置 L2：约 19 个 `subPageId`（cloud_llm…not_interested）；进退须带动画与 `onSettingsSubPageChanged`。
- 文章：`openArticle` / `closeArticle`（禁 `finalizeCloseArticle` 冒充关文）；菜单收藏/翻译/播客/稍后读/问题盒/不感兴趣/分享/重载。
- 面板：`showTagSelection` / `showInfoSelection` / `showAiInsightScope` / `showHiddenTags`；关须走 Host `requestDismiss`。
- 滑动：`ProvideUnifiedListScroll` → `ListScrollSession`；仓库内多处 `scrollToItem` 是回顶/校正，不能当「滑过」。
- 现有 20 个 ViewModel；守卫应扫用户 `fun` ↔ Registry。
- Debug 迁入：`DebugTtsReceiver`（TTS / 推理 zip / QA 内嵌视频）与 `qa_open_article_link`（现已 `openArticleByLink`，可收成 catalog，仍须播进场动画）。

### C. AI 必须 follow 的链

```
用户入口（摘要卡 / 设置行 / 文章菜单读或首页批量）
  → LlmTaskRouter
  → 云：reportCloudTask + ForegroundTaskExecutor
  → 端：OnDeviceTaskQueue + 租约
  → InferenceTaskCoordinator（列表+历史+executionLogLines sidecar）
```

- 选材：`FeedRepository.getCachedOnly` + `DailySourceItemSelector`（收藏→NOW→LATER，排除 SKIP；日 50 / 周 100）。缓存不够则失败写明，禁止夹具。
- 读日志：`addRecord` sidecar；**禁止** `exportRecordsForConfig`（会剥掉 `executionLogLines`）。
- 车道：云/端云同时 running≤1；端侧 LLM≤1（用户搜索 embedding 可并存）；分流优先速览；异档预向量化不误阻塞。
- 禁区：`MnnNative`、自开 HTTP、假入队、`setAutotestSuppress`。

### D. 观察：可复用 vs 必须新建

| 件 | 可复用 | 必须新建 |
|---|---|---|
| logs | DebugSessionDiskLog / InferenceDiskLog / ZipExporter（仅 Debug） | 按 commandId 开窗归并；宿主另拉 `-b all` |
| ui | Gateway + sidecar + 各 VM UiState | `UiPresentationSnapshot`（当前路由/Tip/空态/可见文案） |
| persist | StorageReleaseCatalog + 14810 总表 | 命令前 baseline、后 diff |
| runtime | PerfLog、Choreographer 20ms jank、GlassSampleSession 纯函数、HdrLayerController | FrameMetrics（全仓没有）、玻璃/HDR 快照 emit、按 commandId 绑定 |
| inference/queue | Coordinator queueState、executionLogLines、stageEvents | `queueAnomalies[]` 对照 spec |
| env | PreVecRunModeGate 四态 + ScreenStateMonitor；`onAppResumed` / `onUserLeaveHint`（现仅视频） | `app.background`/`foreground` 真 Home/唤回；后台标明 `uiSnapshot=paused` |

采集：环形缓冲、禁每帧写 Compose State；不得关玻璃/形变。

### E. 产品同步（本版起长期）

增删改页面/功能/交互/视觉须同步 Registry + 目录文档 + Skill。拟规则 `.cursor/rules/app-cli-sync.mdc`。未登记不得装能测；入口删了命令须失败，禁止空成功。

---

## 拟写入的文件路径（须单独点头才写）

- `openspec/changes/v14901-app-cli/proposal.md`
- `openspec/changes/v14901-app-cli/design.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-gateway/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-observe/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-runtime-observe/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-queue-observe/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-env-observe/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-command-catalog/spec.md`
- `openspec/changes/v14901-app-cli/specs/app-cli-product-sync/spec.md`

本轮只写本笔记。未点「写进去」不得落上述草稿。

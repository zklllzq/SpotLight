## Context

1.4.7.02 收敛了液态玻璃、Feed 通知、文章全屏看图等。本次 1.4.7.03 处理 1.4.7.02 后暴露的回归与体系性不一致：资讯视频站点点击跳浏览器、统一面板/弹窗模糊职责混乱且背板毛玻璃在独立窗口不生效、端侧 LLM 切前后台重刷、后台任务息屏假运行、AI 速览补批次、视觉组件不一致、AI 能力管理设置页冗余。

现状基线（来自 Phase 1 探索）：
- 视频直链识别在 `VideoSourceResolver`，B 站适配链 `BilibiliPlayInfoResolver.enrich`；diantv 现象是 VideoSource 被解析为 Unsupported（根因待 Phase 5 logcat 验证，假设 player URL 非 mp4 直链）
- 统一面板/弹窗三层 blur：①页内 Compose BlurEffect 8dp ②窗口 FLAG_BLUR_BEHIND 64px ③背板 Haze frosted tint；用户实测 Haze 在独立 VRI 能生效但卡死，顶栏/底栏 Haze 正常
- 端侧 LLM 驻留 `OnDeviceModelResidencyController`；切前后台 `ProcessLifecycleOwner` + `autoRefreshOnResume` 30min 增量 + `onAppResumed` 120s 无进度 resetEngine
- 后台任务 `PreVecScheduler` 三态门控；FGS + WakeLock 4h；OEM Doze 需电池白名单
- AI 速览 `AiInsightBatchScheduler` + `handoffAfterInboxTriage`；mem-020/021/024 陷阱
- 视觉组件 `UnifiedTopBar`（1.4.7.02 恒显）、`UnifiedButton`（disabled 不一致）、`UnifiedTextField`（1dp 阴影）、`AdaptiveScaffold` Rail frosted strip
- AI 能力管理 `AiCapabilitySettingsScreen` 12 卡 + 4 胶囊菜单

约束：Android Compose / minSdk 31 / 端侧 MNN / 禁自研 AGSL（mem-040）/ 禁换 shadow（mem-044）/ UnifiedMenu 禁分叉（mem-049）/ blur 单点改（mem-051）/ hero 容器形变（mem-053）。

**Surface**: android-native（STOP_3 用户本轮明确选择）

## Goals / Non-Goals

**Goals**:
- 资讯内容页 diantv 直链视频内嵌播放 + 正文链接打开缓存文章 + 图片全屏 GIF 圆角过渡
- 统一面板/弹窗体系收敛，背后遮罩纯暗色，背板毛玻璃生效（解决 Haze 独立 VRI 卡死）
- 统一顶栏/输入框/按钮/横屏侧栏视觉一致
- 端侧 LLM 驻留期切前后台不重刷
- 后台任务息屏真运行（CPU/OpenCL）+ 电池白名单 UI
- AI 速览不再补批次
- AI 能力管理设置页卡片组重构

**Non-Goals**:
- 不引入 `haze-liquidglass` 官方 Maven（mem-040，等官方发布）
- 不改 chip 边距冻结值（mem-004）
- 不换 UnifiedCircleButton shadow 方案（mem-044）
- 不修 mem-045 顶栏部分遮挡 hero 宽度对齐 open 项（另立后续）
- 不处理 API<31 fallback（minSdk 31）
- 不强突破 NPU 后端息屏限制（记入已知限制）
- 不改版本号除 1.4.7.03 外的其它版本字段

## Decisions

### D1. diantv 视频适配 — DiantvPlayInfoResolver + DiantvEmbed（参考 B 站）

**选择**：新建 `util/video/DiantvPlayInfoResolver.kt`，网络请求 player URL → 正则抽取真实 `.mp4?token=` 直链；`VideoSource.kt` 新增 `DiantvEmbed` 类型；`VideoSourceResolver` 增加 `DIANTV_PLAYER` 正则；`VideoBlockView` 增加 `DiantvEmbed` 分支走 ExoPlayer inline。

**理由**：参考 B 站 `BilibiliPlayInfoResolver.enrich` 模式，统一架构；diantv 是直链站点（enrich 后可直接 ExoPlayer 播，无需 WebView）。

**替代**：仅增强 `ArticleContentParser.parseVideoElement` 抽 `data-src` — 不够，因 diantv 真实直链由 player JS 动态生成，静态抽取拿不到。

**token 处理**：点击时实时 enrich，不缓存（STOP_2 决策 diantv-token-expiry: must-fix）。

### D2. 统一面板/弹窗模糊重新分层 — remove-both + Haze 修卡死

**选择**：移除①页内 `unifiedPanelBackgroundBlur`（Compose BlurEffect 8dp）和②窗口 `FLAG_BLUR_BEHIND`（64px）；背板毛玻璃靠③Haze；遮罩纯暗色 alpha。

**理由**：用户要求「移除背后遮罩 blur 只保留暗色遮罩，毛玻璃作用在背板」。用户实测 Haze 在独立 VRI 能生效但卡死 → Phase 5 须解决卡死（可能是 Haze source/effect 在独立窗口的渲染竞争，需调研 Haze 2.0 在 Dialog/BottomSheet VRI 内正确用法）。

**替代**：`remove-1-keep-2`（保留窗口 blurBehind 作背板毛玻璃）— 用户选 `remove-both`，尊重决策。

**红线（STOP_3 用户本轮明确约束）**：**必须用 Haze，受统一渲染管线控制**（`UnifiedGlassSurface`/`FrostedChrome` 单点，mem-051）；Phase 5 调研 Haze 2.0 在独立 VRI 正确用法解决卡死；**不允许改用 RenderEffect blur 替代 Haze，不允许回退 `remove-1-keep-2`** 等非 Haze 方案。mem-040 禁自研 AGSL。

### D3. 统一背板色/透明度/模糊 token — FrostedChrome 单点

**选择**：`FrostedChrome.kt` 新增 `UnifiedPanelDialogBackdropScrimAlpha`（亮暗色）、`UnifiedPanelDialogBackdropBlurRadius`，替代分散的 `UnifiedOverlaySurfaceScrimAlphaLight/Dark`、`unifiedOverlayContainerColor`、窗口 64 等多源。面板与弹窗统一引用。

**理由**：mem-051 单点改；便于后续统一调参。

### D4. 面板高度 min height 规范

**选择**：除修复「未撑满拉到 max」（确认 `wrapContentHeight` + `heightIn(max)` 不被强制 fillMax），设 min height 规范：`UnifiedPanelMinContentHeight = 200dp`（把手 28dp + 标题 40dp + 内容最小 132dp，STOP_3 用户本轮明确选择）。

**理由**：STOP_2 决策 panel-min-height: must-fix；STOP_3 用户定 200dp，防止 1 项内容面板过矮。

### D5. 顶栏滚动驱动显隐 — 重新激活 LocalFrostedBackplateAlpha

**选择**：`TopBarFrostedBackdropHost` 下层可滚内容挂 `LazyListState`/`ScrollState`，计算 `contentOffset > 16.dp`；顶栏 frosted 层 alpha 经 `animateFloatAsState`（**400ms `FastOutSlowInEasing`**，STOP_3 用户本轮明确选择）0→1；重新激活 `LocalFrostedBackplateAlpha` 为动画值（不再 deprecated 恒 1f）。**不要滞回 hysteresis 防抖**（STOP_3 用户本轮明确选择 no-hysteresis：超 16dp 出现，低于 16dp 消失）。横屏双栏各自滚动各自触发各自栏底板显隐（STOP_2 决策 landscape-topbar-reveal）。

**理由**：用户要求「内容上划 16dp 后才出现底板，柔和过渡」。1.4.7.02 恒显是刻意决策，本次回退到显隐（STOP_2 决策 topbar-16dp: accept-risk，QA 验证）。

### D6. 输入框底板 + 按钮 disabled — 单点改 UnifiedTextField/UnifiedButton

**选择**：
- `UnifiedTextField` 容器色从 `scheme.surface` 改为 `frostedChromeBarColor × unifiedButtonScrimAlpha`（**STOP_3 用户本轮明确选择复用按钮 scrim**：0.62 亮/0.45 暗），移除 1dp 阴影（`unifiedTextFieldElevation` = 0）
- `UnifiedCapsuleButton` disabled 增加 `graphicsLayer { alpha = 0.45f }`（STOP_3 用户本轮明确选择 0.45，对齐 `ReadDimAlpha` 已读置灰）；`UnifiedCircleButton` disabled alpha 从 0.20/0.15 调 0.45；`UnifiedTextActionButton` disabled primary alpha 0.45

**理由**：输入框对齐按钮 scrim 与背板区分；按钮 disabled 统一置灰明示不可点击。mem-044 禁换 shadow（仅改 alpha）。

### D7. 横屏侧栏底板 — primaryContainer frosted tint

**选择**：`NavigationRailFrostedStrip` frosted tint 基色从 `frostedChromeBarColor`（White/0xFF242424）改为 `primaryContainer`（#F0F7FF/#141E38），保留 scrim + **Haze blur 20dp**（STOP_3 用户本轮明确选择，与顶栏底栏一致）。复核 `rememberAdaptiveTabItemColors` 图标前景对比度。

**理由**：用户要求主题色蓝底板；`primaryContainer` 柔和且与状态栏一致（STOP_2 决策 sidebar-color: primary-container）。

### D8. 端侧 LLM 驻留保活 — 跳过误判 + 延长 refresh

**选择**：`OnDeviceTaskQueue.onAppResumed` 120s 无进度取消逻辑在驻留开启 + 切前台时延后或跳过（驻留期模型已加载不应 resetEngine）；`HomeViewModel.autoRefreshOnResume` 30min 增量在驻留开启时延长间隔或跳过；`idleUnloadScheduler` 在 ON_STOP 不误触发驻留跳过。

**理由**：驻留期模型已加载，切前台不应重刷 UI 或重载模型。

### D9. 后台任务真运行 — RUNNING_FULL + 白名单 UI + NPU 已知限制

**选择**：`PreVecRunModeGate` 屏幕 OFF + 后台切 `RUNNING_FULL` + FGS + WakeLock；`PreVectorizationStallDiagnostics` 检测 stall 时主动 `releaseAndReacquireWakeLock` 或重启主循环；不感兴趣整理剥离 `backgroundTasksPaused` 门控；新增电池白名单申请 UI（检测未授权提示跳转系统设置）；NPU 后端息屏受限记入已知限制（UI 提示 + 文档）。

**理由**：FGS+WakeLock 不等于 OEM 白名单；mem-034 NPU 争用判定单一来源，CPU/OpenCL 不受主 LLM 加载阻塞。

### D10. AI 速览批次 — handoff 顺序固化 + idle detection + 严守三条 mem

**选择**：
- `HomeViewModel` handoff 顺序（syncSkipLinksFromBuckets + lastAutoBumpKey + taskCompleted + handoffAfterInboxTriage）抽成不可重排序单一函数
- `mergeInsightPendingQueue` 用最新 skip 集合，merged=0 空窗时显式结束当前批次
- bump 抑制改 idle detection：`分流空闲 + 3 秒无新文章`才放行速览（STOP_3 用户本轮明确选择 N=3s，替代固定 5s 窗口，STOP_2 决策）
- worker 结束严格判定 `completed == frozenTotal && pendingQueue.empty`，否则记录未完成原因
- 严守 mem-020/021/024 三条
- mem-036 重过滤与 I/O `withContext(Dispatchers.IO)`

**理由**：mem-020/021/024 是历史踩坑；idle detection 防速览饥饿；严格完成判定杜绝补批次。

### D11. AI 能力管理设置页 — 卡片组 + last-value

**选择**：每能力=一卡片组（5 行连体 First/Middle/Last）：①`UnifiedCardContainer` 标题+副标题+`UnifiedSwitch`（checked = choice != DISABLED）②`UnifiedMenuSettingRow`「运行方式」③「端侧运行后端」④「端侧运行模型」⑤「云侧运行模型」；组间 `UnifiedSectionLabel`+16dp；DISABLED 切回用 last-value（ViewModel 新增持久化「上次 choice」字段，`setModelChoice` 写入 last + 当前）；菜单走 `UnifiedMenuSettingRow` 标准管线（mem-049 禁分叉）；云侧行不可用时整行置灰（D6 alpha 0.45）。

**理由**：对齐 `LlmSettingsScreen` 卡片组规范（mem-041）；mem-029 能力 disable 不设 userStopRequested。

## Risks / Trade-offs

- **[Haze 独立 VRI 卡死未解决]** → Phase 5 实现时调研 Haze 2.0 在 Dialog/BottomSheet VRI 内的正确用法（可能需 Haze source 注册到独立 VRI 根）。**STOP_3 用户本轮明确约束：必须用 Haze，受统一渲染管线控制，不允许改 RenderEffect blur 替代，不允许回退 remove-1-keep-2**。若 Phase 5 调研后仍无法解决卡死，须 Ask 用户决策，不得擅自改方案。
- **[diantv 站点改版]** → DiantvPlayInfoResolver 正则可能失效；mitigation：解析失败时 fallback 到原 Unsupported 路径（外开浏览器），不阻塞文章阅读。
- **[OEM Doze 仍杀]** → 电池白名单申请 UI 提升覆盖率但不保证所有设备；mitigation：UI 提示用户授权 + 记入已知限制。
- **[NPU 后端息屏受限]** → NPU 后端预向量化息屏仍 defer；mitigation：UI + 文档明确「真正执行」仅 CPU/OpenCL 成立。
- **[顶栏 16dp 显隐 1.4.7.02 恒显回退]** → 可能引入滚动抖动；mitigation：滞回 hysteresis 防抖 + 280ms 过渡；QA 验证。
- **[60 行卡片列表滚动疲劳]** → 与当前 12 卡+Spacer 长度相当；mitigation：accept-risk，QA 观察。
- **[输入框对齐按钮后边界模糊]** → mit：QA 验证，必要时改 scrim 介于按钮与背板之间。

## Migration Plan

- 单 change `v14703-release`，Phase 5 TDD 实现，Phase 6 installDebug + manual-qa
- 版本 bump：versionCode 14702→14703，versionName 1.4.7.02→1.4.7.03（独立 Task）
- 文档：README + UPGRADE 刷新（独立 Task）
- 无数据迁移
- 回滚策略：未授权不回滚（mem-042）；编译失败向前最小修复

## Open Questions

- Haze 独立 VRI 卡死的具体解法（Phase 5 实现时调研；**约束：必须用 Haze，受统一渲染管线控制，不允许改 RenderEffect blur 或回退 remove-1-keep-2**）
- diantv 根因 logcat 验证（Phase 5 先实现再让用户验证，STOP_2 已决策 accept-risk-variant）

> 已收口（STOP_3 用户本轮明确决策）：`UnifiedPanelMinContentHeight = 200dp`、idle detection N = 3s、按钮 disabled alpha = 0.45。

## 视觉预览规格

本 change 跳过视觉 mockup 审阅（visual-review-no，STOP_3 用户本轮明确 opt-out，豁免 Phase 4 视觉签字关）。视觉验证改由 Phase 6 installDebug + manual-qa 真机验证。

## 代码健康基线

> 0B health 跑于 2026-07-04T22:36+08:00，分支 frosted-to-liquid-glass

| 类别 | 工具 | 分数 | 状态 | 耗时 | 详情 |
|---|---|---|---|---|---|
| 类型检查 | `./gradlew compileDebugKotlin` | 10/10 | CLEAN | 24s | 0 errors；7 个 deprecation 警告（UnifiedIconButton→UnifiedCircleButton、CompareArrows→AutoMirrored） |
| Android Lint | `./gradlew lintDebug` | 7/10 | WARNING | 121s | 1 error：`PodcastScreen.kt:338` NonObservableLocale（SimpleDateFormat 用 `java.util.Locale.getDefault()` in composable） |
| 单元测试 | `./gradlew testDebugUnitTest` | 7/10 | WARNING | 181s | 1652/1653 pass，1 failed：`ArticleHelperReloadTest.reloadCurrentArticle_emptyBlocks_showsRetryToast`（UncaughtExceptionsBeforeTest，未捕获协程异常） |
| Dead code | — | skip | — | — | 项目无 detekt/knip |
| Shell lint | — | skip | — | — | shellcheck 未装 |

**复合分：8.0/10**（跳过类别按比例重分配 weight）

**3 条建议（按 impact 排序）**：
1. **[HIGH]** 修 `ArticleHelperReloadTest.reloadCurrentArticle_emptyBlocks_showsRetryToast`（Test 7/10，weight 41%）—— UncaughtExceptionsBeforeTest 表明测试体内有未捕获协程异常，须查 `ArticleHelperReloadTest.kt:225`。**STOP_3 用户本轮明确选择纳入本 change 修（Task 10.1）**
2. **[MED]** 修 `PodcastScreen.kt:338` NonObservableLocale（Lint 7/10，weight 26%）—— 改用 `LocalLocale.current.platformLocale`。**STOP_3 用户本轮明确选择不纳入本 change，另立后续**
3. **[LOW]** 清理 deprecation 警告（Typecheck 10/10 但有 7 处）—— `UnifiedIconButton`→`UnifiedCircleButton`、`Icons.Filled.CompareArrows`→`Icons.AutoMirrored.Filled.CompareArrows`。**STOP_3 用户本轮明确选择不纳入本 change，另立后续**

## 测试覆盖图

> 3 eng review 跑于 2026-07-04T22:50+08:00

| 层 | 覆盖 | Task |
|---|---|---|
| 单测·纯逻辑 | `DiantvPlayInfoResolver.enrich` 正则解析 + token 过期/站点改版 fallback | 1.9 |
| 单测·纯逻辑 | `computeHeroCornerMorphProgress` 圆角插值（扩展现有 `FullscreenImageGestureMathTest`） | 2.5 |
| 单测·纯逻辑 | idle detection 判定（分流空闲 + 3s 无新文章） | 6.10 |
| 单测·纯逻辑 | `setModelChoice` last-value 持久化 + DISABLED 映射（mem-029） | 7.9 |
| 现有失败测试修复 | `ArticleHelperReloadTest.reloadCurrentArticle_emptyBlocks_showsRetryToast` 未捕获协程异常 | 10.1 |
| BUILD | 每阶段 `./gradlew assembleDebug` | A1.5/B2.4/C3.7/D4.8/E5.10/F6.9/G7.8 |
| QA·真机 | 每阶段 installDebug + manual-qa（用户验证） | 同上 |
| QA·Haze VRI gate | Phase 5 先小范围验证 Haze 2.0 在 Dialog/BottomSheet VRI 正确用法，再推广（STOP_4 用户本轮明确选择 phase5-research-first） | C3.4a |
| QA·logcat | diantv 根因验证（STOP_2 accept-risk-variant） | A1.5 |

**STOP_4 用户本轮明确决策**：
- 测试覆盖够（4 单测 + BUILD + QA + 10.1），不加更多
- Haze VRI gate = phase5-research-first（先小范围验证再推广）
- 顶栏 no-hysteresis 抖动 = accept-risk-no-gate（STOP_3 已选 no-hysteresis，不加额外 QA gate）

## 根因与验证计划

> 4 investigate 跑于 2026-07-04T22:55+08:00

### 根因 1：diantv 视频被解析为 Unsupported

- **现象**：资讯内容页 diantv.tmtpost.com 视频已识别 + 有封面图缓存，但点击后跳浏览器打开（非内嵌播放）
- **根因假设**（explore-notes §STOP_2）：`ArticleContentParser` 抽取的是 player URL（非 .mp4 直链），`VideoSourceResolver` 将其解析为 `Unsupported`
- **修复**：新建 `DiantvPlayInfoResolver` 网络请求 player URL → 正则抽取真实 `.mp4?token=` 直链（参考 B 站 `BilibiliPlayInfoResolver.enrich`）；`VideoSource.DiantvEmbed` 承载 enriched 直链；点击时实时 enrich 不缓存（STOP_2 diantv-token-expiry: must-fix）
- **验证**（STOP_2 accept-risk-variant）：先实现再 installDebug，用户 logcat 验证 diantv 视频内嵌播放（Task A1.5）

### 根因 2：Haze 在独立 VRI（Dialog/BottomSheet 独立窗口）内卡死

- **现象**：用户实测 Haze 在独立 VRI 能生效但卡死；顶栏/底栏（非独立 VRI）Haze 正常
- **根因假设**（design D2）：Haze source/effect 在独立窗口的渲染竞争
- **修复约束**（STOP_3 用户本轮明确）：必须用 Haze，受统一渲染管线控制（`UnifiedGlassSurface`/`FrostedChrome` 单点，mem-051）；不允许改 RenderEffect blur 替代，不允许回退 remove-1-keep-2
- **验证**（STOP_4 phase5-research-first）：Phase 5 先在 1 个 Dialog/BottomSheet 小范围验证 Haze 2.0 正确用法（可能须 Haze source 注册到独立 VRI 根），卡死则调研 Haze 体系内替代（仍须 Haze），验证通过后再推广（Task C3.4a GATE）

## 统一审计报告

> 分支：frosted-to-liquid-glass | 更新：2026-07-04T22:55+08:00
> 审计范围：0B health + 1 CEO + 3 eng + 4 investigate + memory 合规（跳过 0A office-hours / 2A design-consultation / 2B plan-design-review，因 13 项用户明示 + 视觉 opt-out + design.md 已含决策）

### 一句话结论

13 项 P0 + 1 基线测试修复，单 change 立项完整，0B health 复合分 8.0/10，1 CEO HOLD SCOPE 确认无砍项无扩项，3 eng 4-section review PASS（Haze VRI gate=phase5-research-first），4 investigate 两个根因均有验证计划，memory 合规 PASS；可实施，Phase 5 须先验 Haze 独立 VRI 卡死解法。

### 阶段状态（表）

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 13 项用户明示，问题陈述清晰 |
| 0B health | DONE | 复合分 8.0/10；typecheck 10/10、lint 7/10（1 error NonObservableLocale）、test 7/10（1 failed ArticleHelperReloadTest）；失败测试纳入 Task 10.1，lint+deprecation 另立后续 |
| 1 CEO | DONE | HOLD SCOPE；13 项 P0 + Task 10.1；complexity check smell 可解释（13 项跨 7 阶段文件多必然），minimum set 无砍项无扩项 |
| 2A design-consultation | SKIP | 有 UI 但视觉 opt-out（STOP_3 用户本轮明确），design.md 已含 D1-D11 决策 |
| 2B plan-design-review | SKIP | 视觉 opt-out（STOP_3），豁免 Phase 4 视觉签字关 |
| 3 eng-review | DONE | 4-section PASS；测试覆盖够（4 单测+BUILD+QA+10.1）；Haze VRI gate=phase5-research-first；顶栏 no-hysteresis 抖动=accept-risk-no-gate |
| 4 investigate | DONE | 两根因：diantv VideoSource Unsupported（先实现再 logcat 验证）；Haze VRI 卡死（Phase 5 小范围验证 Haze 2.0 正确用法） |

### 你已确认的决定

**STOP_1（Explore）**：
- 单 change v14703-release（非拆分）
- blur-layers: remove-both
- AI 能力布局：每能力=5 行连体卡片组 + 组间 16dp
- 横屏侧栏底板：primaryContainer 主题蓝
- 视频根因：先实现再 installDebug 让用户验证

**STOP_2（Critic）**：
- Haze VRI：能生效但卡死，须 Phase 5 解决（不考虑 API<31 fallback，minSdk 31）
- 顶栏 16dp 显隐：恢复滚动驱动，QA 验证
- 60 行卡片列表：accept-risk
- 电池白名单 UI：must-fix
- handoff 顺序：must-fix（严守 mem-020/021/024）
- diantv token：实时 enrich 不缓存
- 横屏双栏：各自滚动各自触发
- DISABLED 切回：use-last-value
- bump 抑制：use-idle-detection
- mem-045 顶栏遮挡 hero：另立后续（accept-risk）
- 面板 min height：must-fix
- 输入框对齐按钮 scrim：accept-risk
- NPU 后端息屏受限：must-fix 记入已知限制
- 13 项全同 P0：accept-risk
- 视频根因验证：accept-risk-variant（先实现再验证）

**STOP_3（Propose）**：
- surface: android-native
- 视觉审阅：opt-out
- 面板 min-height: 200dp
- idle detection N: 3s
- Haze VRI 解法: 必须用 Haze，受统一渲染管线控制，不允许改 RenderEffect/回退 remove-1-keep-2
- 按钮 disabled alpha: 0.45
- 顶栏显隐动画: 400ms FastOutSlowInEasing
- 顶栏滚动防抖: no-hysteresis
- 输入框 scrim: 复用按钮 scrim（0.62/0.45）
- 横屏侧栏 Haze blur: 20dp
- 单元测试: 纳入 tasks.md（1.9/2.5/6.10/7.9）
- 失败测试修复: 纳入 Task 10.1
- lint error + deprecation: 不纳入，另立后续

**STOP_4（Audit）**：
- 0B health: write-baseline（写入 design.md 代码健康基线段）
- 1 CEO: hold-scope
- 3 eng: 测试覆盖够、Haze VRI gate=phase5-research-first、顶栏抖动=accept-risk-no-gate
- 4 investigate: confirm-write

### 待你决定

- Haze 独立 VRI 卡死的具体解法（Phase 5 调研 Haze 2.0 在 Dialog/BottomSheet VRI 正确用法；STOP_3 约束必须 Haze，不允许改 RenderEffect/回退 remove-1-keep-2；若 Phase 5 调研后仍无法解决须 Ask 用户决策）
- diantv 根因 logcat 验证（Phase 5 先实现再让用户验证，STOP_2 accept-risk-variant）

### 专业修改摘要

1. **测试覆盖**（STOP_3 yes-add-tests + STOP_4 enough）：tasks.md 已加 4 单测 Task（1.9/2.5/6.10/7.9）+ 1 失败测试修复 Task（10.1）；BUILD + QA 每阶段覆盖；Haze VRI gate C3.4a
2. **架构对齐**：DiantvPlayInfoResolver 须严格镜像 `BilibiliPlayInfoResolver` 接口契约（enrich 签名、失败 null 返回），便于未来统一 `VideoPlayInfoResolver` 抽象
3. **Haze VRI 风险**（STOP_3 必须 Haze + STOP_4 phase5-research-first）：Phase 5 先小范围验证 Haze 2.0 在 ModalBottomSheet/Dialog 独立 VRI 正确用法，再推广；卡死则调研 Haze 体系内替代，须 Ask 用户决策，不得擅自改 RenderEffect/回退 remove-1-keep-2
4. **memory 合规**：proposal/design 已含 `## 项目记忆合规`，触达 mem-002/020/021/022/024/029/031/032/034/036/039/040/041/042/044/049/051/053/054，无 override。**Memory 合规：PASS**

### 明确不做（NOT in scope）

- 不自研 AGSL（mem-040）
- 不改 chip 边距冻结值（mem-004）
- 不换 UnifiedCircleButton shadow 方案（mem-044）
- 不修 mem-045 顶栏遮挡 hero 宽度对齐 open 项
- 不处理 API<31 fallback（minSdk 31）
- 不强突破 NPU 后端息屏限制
- 不改 1.4.7.03 外的其它版本字段
- 不开视觉 mockup 审阅（opt-out）
- 不修 PodcastScreen NonObservableLocale lint error（STOP_3 另立后续）
- 不清理 deprecation 警告（STOP_3 另立后续）

**VERDICT:** 可实施（Phase 5 须先验 Haze 独立 VRI 卡死解法，STOP_3 约束必须 Haze；0B health 失败测试 Task 10.1 须修）

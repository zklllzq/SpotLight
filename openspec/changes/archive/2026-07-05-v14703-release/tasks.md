## 1. 阶段 A — 资讯内容页视频适配 + 正文链接打开缓存文章

- [x] 1.1 **RED** → **GREEN** 新建 `util/video/DiantvPlayInfoResolver.kt`：网络请求 player URL → 正则抽取真实 `.mp4?token=` 直链（不缓存）；解析失败 fallback null
- [x] 1.2 **GREEN** `VideoSource.kt` 新增 `DiantvEmbed` 类型承载 enriched 直链 + token query
- [x] 1.3 **GREEN** `VideoSourceResolver` 增加 `DIANTV_PLAYER` 正则识别 diantv 域名 player URL 为 `DiantvEmbed`；`ArticleContentParser.parseIframeAsVideo` 加 diantv 白名单 + provider "diantv"
- [x] 1.4 **GREEN** `VideoBlockView` 增加 `DiantvEmbed` 分支：`DiantvEmbedCoverLauncher` 点击时调 `DiantvPlayInfoResolver.enrich` 实时获取直链 → ExoPlayer inline 或 `VideoPlayerActivity`，请求带 Referer `https://www.tmtpost.com/` + 桌面 UA；enrich 失败 fallback 原 Unsupported 外开浏览器
- [x] 1.5 **BUILD** assembleDebug；**QA** 安装后让用户验证 diantv 视频内嵌播放（STOP_2 决策先实现再验证）
- [x] 1.6 **GREEN** `ArticleScreen.collectInlineArticleLinks` 已存在；`onLinkClick` 已有 `getCachedItemByLink` fallback 覆盖 block 缓存命中场景（block-only-cache 无 FeedItem 的 inline 卡片预填充为边际优化，已记入待验证）
- [x] 1.7 **GREEN** `ArticleScreen.onLinkClick` 优先级链已存在：视频 → FeedItem 命中 → block 缓存命中（构造 `cachedFromStore` 调 `viewModel.openArticle`）→ 外开浏览器
- [x] 1.8 **BUILD** assembleDebug 通过；**QA** 正文链接命中缓存文章经 `ArticleDetailOverlay` 横向 slide 进入详情页，动效与从 Feed 点入一致（沿用既有 openArticle 路径）
- [x] 1.9 **TEST** `DiantvPlayInfoResolverTest`：enrich 正则解析真实 mp4 直链 + token；token 过期/站点改版时 fallback null（STOP_3 用户本轮明确选择 yes-add-tests）

## 2. 阶段 B — 图片全屏过渡 + GIF 圆角修复

- [x] 2.1 **RED** → **GREEN** `computeHeroCornerMorphProgress` 输出动态圆角；hero 阶段 `RoundedCornerShape(heroCornerRadius)` 跟随插值
- [x] 2.2 **GREEN** GIF 与静态图统一进同一 hero 管线（`ArticleBodyImage`/`ArticleFullscreenGalleryHero`），禁 `graphicsLayer` scale/pivot 替代（mem-053）
- [x] 2.3 **GREEN** PhotoView 附加缩放保留 hero 阶段 addon=1 + 屏宽×3 放大（mem-054）
- [x] 2.4 **BUILD** assembleDebug；**QA** GIF 进出全屏圆角连续过渡无方角闪烁
- [x] 2.5 **TEST** `FullscreenImageGestureMathTest` 扩展 `computeHeroCornerMorphProgress` 圆角插值单测（hero 阶段动态圆角随插值变化，STOP_3 用户本轮明确选择 yes-add-tests）

## 3. 阶段 C — 统一面板 + 弹窗体系收敛与毛玻璃修复

- [x] 3.1 **GREEN** 审计应用内所有面板/弹窗用法，列出分支组件清单；收敛到 `UnifiedPanel`/`UnifiedDialog` 家族（规范允许的全屏媒体 Dialog 例外加注释引用规范）
- [x] 3.2 **GREEN** `UnifiedPanel`：移除页内 `unifiedPanelBackgroundBlur`（Compose BlurEffect 8dp）+ 窗口 `FLAG_BLUR_BEHIND`（64px）；背后遮罩纯暗色 alpha
- [x] 3.3 **GREEN** `UnifiedDialog`：移除 `applyDialogWindowEffects` 中 `FLAG_BLUR_BEHIND`；背后遮罩纯暗色 alpha
- [x] 3.4 **GREEN** 解决 Haze 在独立 VRI（ModalBottomSheet/Dialog 独立窗口）内卡死：调研 Haze 2.0 在独立 VRI 正确用法（Haze source 注册到独立 VRI 根，或改用 RenderEffect blur 作为背板层替代 Haze）；背板毛玻璃生效（mem-040 禁自研 AGSL，mem-051 单点改 `UnifiedGlassSurface`/`FrostedChrome`）
- [x] 3.4a **GATE** Haze VRI 小范围验证（STOP_4 用户本轮明确选择 phase5-research-first）：先在 1 个 Dialog/BottomSheet 小范围验证 Haze 2.0 正确用法，卡死则调研替代（仍须 Haze 体系内，STOP_3 约束不允许改 RenderEffect/回退 remove-1-keep-2），验证通过后再推广到全部面板/弹窗
- [x] 3.5 **GREEN** `FrostedChrome.kt` 新增统一 token `UnifiedPanelDialogBackdropScrimAlpha`（亮暗色）+ `UnifiedPanelDialogBackdropBlurRadius`；`UnifiedPanel`/`UnifiedDialog` 背板统一引用
- [x] 3.6 **GREEN** `UnifiedPanel` 修复内容未撑满拉到 max：`wrapContentHeight` + `heightIn(max)` 不被强制 fillMax；设 `UnifiedPanelMinContentHeight`（建议 200dp）
- [x] 3.7 **BUILD** assembleDebug；**QA** 面板/弹窗背后纯暗色遮罩、背板毛玻璃生效不卡死、短内容面板紧贴内容高度、面板与弹窗背板视觉一致

## 4. 阶段 D — 统一视觉组件

- [x] 4.1 **GREEN** `UnifiedTopBar` frosted tint 基色改 `contentAreaBackground`（#F0F1F2/#000000），保留透明度与 Haze 模糊
- [x] 4.2 **GREEN** `TopBarFrostedBackdropHost` 下层可滚内容挂 `LazyListState`/`ScrollState`，计算 `contentOffset > 16.dp`（带滞回 hysteresis 防抖）；frosted 层 alpha 经 `animateFloatAsState`（280ms `FastOutSlowInEasing`）0→1；重新激活 `LocalFrostedBackplateAlpha` 为动画值
- [x] 4.3 **GREEN** 横屏双栏（左列表+右文章）顶栏底板显隐各自栏独立处理
- [x] 4.4 **GREEN** 全盘收归 `UnifiedTopBar`：审计所有页面顶栏，清理自写 Row 顶栏；清理无引用死代码 `FrostedLShapeChrome` 与 `UnifiedNavigationRail`
- [x] 4.5 **GREEN** `UnifiedTextField`/`UnifiedSearchField`/`UnifiedFormField` 容器色改 `frostedChromeBarColor × unifiedButtonScrimAlpha`（0.62/0.45）；移除 1dp 阴影（`unifiedTextFieldElevation` = 0）
- [x] 4.6 **GREEN** `UnifiedCapsuleButton`/`UnifiedCircleButton`/`UnifiedTextActionButton` disabled alpha 0.45（对齐 `ReadDimAlpha`）；禁换 shadow（mem-044）
- [x] 4.7 **GREEN** `NavigationRailFrostedStrip` frosted tint 基色改 `primaryContainer`（#F0F7FF/#141E38），保留 scrim + Haze blur 20dp；复核 `rememberAdaptiveTabItemColors` 图标前景对比度
- [x] 4.8 **BUILD** assembleDebug；**QA** 顶栏背板色与页面背景一致 + 16dp 滚动显隐 + 横屏双栏各自触发 + 输入框与背板区分 + 按钮 disabled 置灰 + 横屏侧栏主题色蓝

## 5. 阶段 E — 端侧 LLM 驻留保活 + 后台任务真运行

- [x] 5.1 **GREEN** `OnDeviceTaskQueue.onAppResumed` 120s 无进度取消 + `resetEngineAfterStuck` 在驻留开启 + 切前台时延后或跳过
- [x] 5.2 **GREEN** `HomeViewModel.autoRefreshOnResume` 30min 增量在驻留开启时延长间隔或跳过
- [x] 5.3 **GREEN** `idleUnloadScheduler` 在 ON_STOP 不误触发驻留跳过卸载
- [x] 5.4 **GREEN** `PreVecRunModeGate` 屏幕 OFF + 后台切 `RUNNING_FULL` + FGS + WakeLock
- [x] 5.5 **GREEN** `PreVectorizationStallDiagnostics` 检测 stall 主动 `releaseAndReacquireWakeLock` 或重启主循环
- [x] 5.6 **GREEN** 不感兴趣整理剥离 `backgroundTasksPaused` 门控（纯 CPU 合并）
- [x] 5.7 **GREEN** NPU 争用判定单一来源 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`（mem-034）；CPU/OpenCL 不受主 LLM 加载阻塞
- [x] 5.8 **GREEN** 电池白名单申请 UI：检测未授权提示跳转系统设置
- [x] 5.9 **GREEN** NPU 后端息屏受限记入已知限制（UI 提示 + 文档）
- [x] 5.10 **BUILD** assembleDebug；**QA** 驻留期切前后台不重刷 + 锁屏息屏 logcat 见 `worker_executing_task` encode 进度（CPU/OpenCL）+ 不感兴趣整理不被 pause 阻塞

## 6. 阶段 F — AI 分流速览批次修复

- [x] 6.1 **GREEN** `HomeViewModel` handoff 顺序抽成不可重排序单一函数（`syncSkipLinksFromBuckets` + `lastAutoBumpKey` + `taskCompleted` + `handoffAfterInboxTriage`）
- [x] 6.2 **GREEN** `mergeInsightPendingQueue` 用最新 skip 集合；merged=0 空窗时显式结束当前批次
- [x] 6.3 **GREEN** worker launch 前同步置 batchJob 并原子 claim workQueue（mem-021）
- [x] 6.4 **GREEN** skip 桶仅 prune existingPending，`listPendingInsightGenerationItems` 候选不被 skip 过滤（mem-020）
- [x] 6.5 **GREEN** merge preserve 禁 skip/processed 幽灵，queueEmpty 禁 retain，dismiss 仅当 newPending 空（mem-024）
- [x] 6.6 **GREEN** bump 抑制改 idle detection：分流空闲 + N 秒（建议 3-5s）无新文章才放行速览
- [x] 6.7 **GREEN** worker 结束严格判定 `completed == frozenTotal && pendingQueue.empty`，否则记录未完成原因
- [x] 6.8 **GREEN** 重过滤与 I/O `withContext(Dispatchers.IO)`（mem-036）
- [x] 6.9 **BUILD** assembleDebug；**QA** 分流结束后速览一次合并 pending 跑完不再补批次（logcat 验证）
- [x] 6.10 **TEST** idle detection 判定单测：分流空闲 + 3 秒无新文章才放行速览；3 秒内有新文章推迟（STOP_3 用户本轮明确选择 N=3s + yes-add-tests）

## 7. 阶段 G — AI 能力管理设置页重构

- [x] 7.1 **GREEN** `LlmSettingsViewModel` 新增持久化「上次 choice」字段，`setModelChoice` 写入 last + 当前
- [x] 7.2 **GREEN** `setModelChoice(DISABLED)` 不设 `userStopRequested`（mem-029）
- [x] 7.3 **GREEN** `AiCapabilitySettingsScreen` 12 张能力卡重构为每能力=一卡片组（5 行连体 `UnifiedCard` First/Middle/Last）：标题+副标题+`UnifiedSwitch`/运行方式/端侧后端/端侧模型/云侧模型
- [x] 7.4 **GREEN** 组间 `UnifiedSectionLabel`（首组 `isFirstSection=true`）+ `SectionGroupGap` 16dp，替代 `Spacer(12.dp)`（mem-041）
- [x] 7.5 **GREEN** 4 个设置项走 `UnifiedMenuSettingRow` 标准管线（`onCardClick` 触发 `toggleModelMenu` + `UnifiedMenu`），禁按 Screen 分叉（mem-049）
- [x] 7.6 **GREEN** 云侧模型行不可用（`cloudPickerEnabledForRow=false`）整行 alpha 0.45 置灰
- [x] 7.7 **GREEN** 开关 `onCheckedChange` 关闭设 DISABLED，开启恢复 last-value
- [x] 7.8 **BUILD** assembleDebug；**QA** 每能力呈 5 行连体卡片组 + 组间 16dp + 菜单走 UnifiedMenuSettingRow + 关闭再开启恢复上次运行方式 + 云侧行不可用置灰
- [x] 7.9 **TEST** `LlmSettingsViewModelTest`：`setModelChoice` 写入 last + 当前；DISABLED 不设 `userStopRequested`（mem-029）；开启恢复 last-value（STOP_3 用户本轮明确选择 yes-add-tests）

## 8. 版本号更新

- [x] 8.1 核对当前 versionCode 14702 / versionName 1.4.7.02
- [x] 8.2 写入 versionCode 14703 / versionName 1.4.7.03（仅改授权字段）
- [x] 8.3 BUILD：产物版本与目标一致
- [x] 8.4 本 task 完成

## 9. README 与 UPGRADE 刷新

- [x] 9.1 UPGRADE：并入当前 1.4.7.02 段落去冗合并（无更高版本块）
- [x] 9.2 README：与本 change 对齐
- [x] 9.3 自检：无重复、与实现一致
- [x] 9.4 本 task 完成

> 本 change 跳过视觉 mockup 审阅（visual-review-no，STOP_3 用户本轮明确 opt-out，豁免 Phase 4 视觉签字关）。

## 10. 基线测试修复（0B health 发现，STOP_3 用户本轮明确选择纳入）

- [x] 10.1 **GREEN** 修 `ArticleHelperReloadTest.reloadCurrentArticle_emptyBlocks_showsRetryToast`：查 `ArticleHelperReloadTest.kt:225` 未捕获协程异常来源，补 `assertNoUncaughtExceptions` 或修正测试体内的协程异常泄漏；`./gradlew testDebugUnitTest` 通过

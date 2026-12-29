---
type: Explore Notes
title: Explore — v14715-batch1-unified-ai-feed
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-17T15:55:00+08:00
change: v14715-batch1-unified-ai-feed
---

# Explore — v14715-batch1-unified-ai-feed

- 路径：`explore-then-analyst`
- `investigator: used` — 大仓；graphify 若干 query 未收敛到 ≤3 模块，委派 3 路 Explore 定位调用链
- `graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，未 bootstrap
- 版本：现网 `versionName=1.4.7.14` / `versionCode=14714`；调用消息目标 **1.4.7.15**（versionCode 惯例 14715，Phase 3 对照写入）
- surface：Android 原生（待 STOP_1 确认）

## graphify

| query 主题 | 收敛 | 要点 |
|------------|------|------|
| UnifiedMenu / Card / BottomToolbar | 宽（447） | 入口：`UnifiedMenu.kt`、`UnifiedCard.kt`、`UnifiedBottomToolbar`、`UnifiedMenuSettingRow`、`DataCleanupScreen`、`HomeScreen` |
| AI favorite / capability default | 偏 InferenceTaskState | 需代码补：`HomeViewModel.runSilentAutoSummaryIfNeeded`、`AiCapability.defaultChoice` |
| 清理/冷却 | 偏 default() | 需代码补：`DataCleanupScreen`、`FeedCacheDataStore.last_refresh_completed_at` |
| 列表动画 | 偏 FadeEdge | 需代码补：`UnifiedSummarySection`、`HomeFeedListItemAnimations` |
| 窄 query SettingRow/DataCleanup/TabColors | 231 | 与代码探索一致：`UnifiedMenuSettingRow`、`DataCleanupScreen`、`AiCapabilitySettingsScreen` |

结论：图谱能指到 unified / settings / home 社区，收藏队列与字数常量靠代码探索收口。

## 历史记忆核对

### 边界与禁区

| id | 结论 | 说明 |
|----|------|------|
| mem-001 | 已核对 | 项 7 确认弹窗须 `VerticalScrollWithFadeEdge`，禁 DstIn |
| mem-002 | 不适用 | 不改图片 crossfade |
| mem-003 | 已核对 | 菜单/底栏对比只改前景，禁 Haze 冒充 C |
| mem-004 | 不适用 | 不改 chip 边距 |
| mem-067 | 已核对 | 项 3 不改底栏 hazeSource 树 |
| mem-068 | 已核对 | 项 7 删除确认走 `unifiedDestructiveActionColor` |
| mem-042 | 已核对 | 流程：禁擅自 restore/对照 HEAD |
| mem-066 | 已核对 | 新确认窗禁 `FLAG_BLUR_BEHIND` |
| mem-071 | 不适用 | 不改 morph clip |
| mem-020 | 待确认 | 收藏 merge 是否同类 skip 误滤（项 4） |
| mem-021 | 待确认 | 收藏 claim 时序（项 4） |
| mem-033 | 已核对 | 项 8 勿用重复 key 顶动画 |
| mem-076 | 已核对 | 禁降 blur/形变/tint-only 换对比 |
| mem-077 | 已核对 | 项 7 弹窗走 `unifiedDialogCardWidth` |
| mem-078 | 已核对 | 弹窗滚动与按压解耦 |
| mem-079 | 待确认 | 标签展示若改须接 InteractiveChrome |
| mem-080 | 不适用 | 不改跨 pane blur |
| mem-081 | 不适用 | 不改面板拖拽 |
| mem-105 | 不适用 | 不改旋转遮罩 |
| mem-106 | 不适用 | 不延长 beginFreeze |
| mem-122 | 不适用 | 不改圆边 AA |

### 架构锚点

| id | 结论 | 说明 |
|----|------|------|
| mem-006 | 待确认 | 清资讯缓存是否动 Coil 封面 |
| mem-007 | 待确认 | 清缓存后首次刷新 vs 冷启动稳定窗 |
| mem-013 | 待确认 | 清列表后 pending flush |
| mem-017 | 已核对 | 项 4 须经 `ForegroundTaskExecutor` 租约 |
| mem-023 | 待确认 | 收藏是否误走 insight scheduler |
| mem-026 | 已核对 | 项 6 debug 默认关须走 capability lifecycle |
| mem-034 | 待确认 | 清缓存是否动 `vector_store.db` |
| mem-035 | 已核对 | 任务列表勿 N 次订阅整份 queueState |
| mem-039 | 已核对 | 不覆盖 `LocalLiquidGlassEnabled` |
| mem-058 | 已核对 | Toast/设置文案走 DisplayCopy |
| mem-069 | 已核对 | 项 3 只改选中色 API，不另起底栏 |
| mem-070 | 已核对 | 不旁路 InteractiveChrome 物理 |
| mem-073 | 不适用 | 不改预选振动 |
| mem-092 | 已核对 | 不旁路 `LiquidGlassBlurBackendPolicy` |
| mem-093 | 已核对 | 菜单采 MenuSample，不自采样 |
| mem-094 | 已核对 | 清缓存后 warmup / lastLoaded |
| mem-099 | 已核对 | 不合并 Page/Overlay 采样角色 |
| mem-100 | 已核对 | 菜单 overlay 走 OverlayCaptureStack |
| mem-101 | 不适用 | 不改保护窗 |
| mem-109 | 不适用 | 不改旋转 Preserver |
| mem-117 | 不适用 | 不改 HDR |

### 流程偏好

暂无条目。

---

## 代码探索（8 项）

### 1 统一菜单单选/多选 icon

- 入口：`UnifiedMenu.kt` `UnifiedMenuItem`
- 选中：多选 `Icons.Default.CheckBox`，单选 `RadioButtonChecked`；**tint = `colorScheme.primary`（18dp）**
- 文案：`onSurface`；预选未选中：`tertiary × 0.62`
- 背板：方案 C `LiquidGlassSolutionCStyle.Menu`（scrimFactor 0.72）；方案 B Haze + `frostedChromeScrimAlpha`
- **改**：前景 icon 样式/颜色（可抽 `menuSelectionIconTint()`）；可选描边/容器提高玻璃上对比
- **禁**：调 Menu scrim/blur/折射地板、改 `UnifiedCheckbox`（菜单未走）

### 2 卡片右侧菜单锚在左侧

- 场景匹配：`UnifiedMenuSettingRow`（右侧 `UnifiedOptionValue` + 上下箭头），非摘要卡 `ExpandMore`
- 结构：`Box { UnifiedCard(全宽); menuContent() }` → `UnifiedMenu` 锚 **父 Box 左缘**
- 象限：`resolveMenuCornerAlignment` 右侧空间够 → `TopStart` → 菜单左缘贴锚点左缘 = **卡片左缘**
- 对照：`UnifiedFilterDropdownBar` 把 Menu 与按钮同 Box
- **改**：Menu 挂到右侧值区 Box；或给 `UnifiedMenu` 可选锚点
- **禁**：改全局象限算法、各页 `popupOffset.x` 硬凑、退回嵌套 Popup

### 3 底栏已选中 icon/文字

- 入口：`IconScaffolding.kt` `rememberAdaptiveTabItemColors` / `adaptiveTabSelectedColor`
- 选中：`colorScheme.tertiary`；未选中：亮黑/暗白 100%（刻意）
- 壳：`UnifiedBottomCapsuleBar` + `FrostedBarBackgroundLayer`（BottomBar C scrimFactor 0.38，页面更透）
- **改**：只加强选中前景 token
- **禁**：调底栏 glass scrim/haze 树、Screen 散落 tint、把未选中改回 onSurface（除非用户要）

### 4 AI 收藏任务消失/未执行

```
A 运行中 → 打开 B 入队收藏 → 停当前页 → 稍后退出 → 任务列表无 A
```

- 关页：`ArticleHelper.closeArticle` **不 cancel** 收藏（注释：离开后继续）
- 入队：`HomeViewModel.runSilentAutoSummaryIfNeeded`（`appScope`）；协调器同 `articleLink` 仅一条收藏
- **全局单旗标** `favoriteAutoSummaryGenerating`：B 的 skip/完成会把旗标打 false，A 仍可能在跑 → 页内态与队列不一致
- 入队前窗口：查 API/余额/feed 后才 `runWithTaskId`；此间协调器无卡片
- 端侧：`OnDeviceTaskQueue` SUMMARY 单 worker 串行；`cancelTask` 会 `taskCancelled` + worker skip
- 租约：`ForegroundTaskExecutor.awaitTurn` 协调器无 taskId → 10s 后 abort
- 关页本身不是清队列；更像 **入队竞态 / 全局旗标 / cancel 链 / 租约 abort**
- 需 log 分端侧 vs 云端、A 是未入队还是入队后被摘

### 5 标签「/」与一句话字数

| 层 | 现状 |
|----|------|
| Prompt 云/端 full | summary ≤**200** 字；标签 2–8 字；**未禁 /** |
| 端侧 salvage `looksLikeFavoriteTag` | ≤12 字；拒句读/`{}[]:,`；**不含 /** |
| 云端 `ContentOutputGuard.isValidFavoriteTag` | 2–24 字符；**无符号黑名单 → / 可入库** |
| 落库 `normalizeFavoriteTagsForStore` | 只做 rename alias |
| summary 上限 | `FAVORITE_ONE_LINE_SUMMARY_MAX_CHARS=200`（= 速览 narrative） |
| 端侧 tokens | `FAVORITE_ONE_LINE_SUMMARY_MAX_NEW_TOKENS=320` |
| summary **底线** | 非空/非垃圾/非仅复述标题；**无最小字数** |

用户要：禁 `/` 等符号；**提高**端侧一句话上限与底线。**具体数字调用消息未给。**

### 6 Debug AI 能力默认全关

- `AiCapability.defaultChoice`：多数 `CLOUD_ONLY`，播客/速览/分流等 `ON_DEVICE_WHEN_OFFLINE`；**无 DISABLED**
- `OnDeviceLlmDataStore.resolveModelChoice`：无键 → `capability.defaultChoice`
- Debug/Release **未分叉**；无 `BuildConfig.DEBUG → DISABLED`
- Autotest 恢复亦回 `CLOUD_ONLY`
- 「默认值」= 无键回落 vs 覆盖已有 debug 偏好 → 待决策

### 7 清理资讯缓存 + 重启 + 跳过 1 分钟刷新

- 页：`DataCleanupScreen` 组「资讯数据清理」（译文/速览/画像/播客），模式：`UnifiedCard`+`UnifiedCardRow`+胶囊「清理」→ `UnifiedDeleteConfirmDialog`
- **无**「清理资讯缓存」项；无现成 `clearAllFeedCache()`
- 缓存落点：`FeedCacheDataStore`（`feed_items` / json / `last_refresh_completed_at`）、`article_block_cache_v2/`、详情快照、译文、DCS、SVG、视频封面；关联模板 `FeedRepository.clearArticleAssociatedCaches`
- 1 分钟：`HomeViewModel.isWithinRefreshCooldown` + DataStore `last_refresh_completed_at`（60_000ms）
- **无**统一进程重启 API；现有清理只 toast
- 用户：确认后清资讯内容+关联+列表 → toast → **3 秒重启** → 重启后**首次刷新**可跳过 1 分钟
- 范围待决：收藏/已读/不感兴趣/RSS 源/速览（已有独立项）/Coil/向量库

### 8 资讯 TAB 收起后多余位移动画

- `UnifiedSummarySection`：`LaunchedEffect(pagerState.currentPage)` **强制** `expandedPage=null` + `onSummaryCollapsed()`
- 高度：`animateIntAsState` 320ms；外层 `recentlySwitchedSummaryPage` 500ms 再套 `animateContentSize(spring)`
- `summary_section`：`animateItem(placementSpec=null)`；feed 卡：`groupMoveSpecs` **520ms** placement
- 摘要高度回落 → 下方资讯卡 Y 偏移 → 静止期仍走 placement；随后竖滑像「多一次重刷位移」
- **禁**：为修动画改 chip/顶栏冻结边距；AI 分流卡再套一层 `animateContentSize`

```
横滑切页 → expanded=null
        → 摘要高度收起 + 500ms contentSize
        → feed 项 520ms placement
        → 用户竖滑时动画未完 / 二次 layout
```

---

## 需求分析报告：1.4.7.15 第一批优化

### 1. 问题定义

玻璃背板上菜单选中标与底栏选中态对比不足；设置卡片菜单锚点错位；AI 收藏队列在多篇切换后不可见/可能未跑；端侧收藏标签带 `/`、一句话过短且无底线；Debug 能力默认全开不便调试；缺少「清资讯缓存并重启、首次刷新免冷却」；资讯摘要横滑收起后列表多一次位移动画。

来源：用户书面 8 项。紧迫性：版本 1.4.7.15 第一批，体验+可靠性并列。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 主用户 | 玻璃上能看清选中、菜单跟手、收藏任务可信、能清缓存重来 | 对比差、菜单跑左、任务丢、标签脏、列表跳 |
| Debug 开发 | 能力默认关，避免误跑云/端 | 现默认 CLOUD_ONLY / 端侧离线 |
| 内部 | 一批 8 项同 change，不降玻璃/动效 | 范围与数字未全定时易返工 |

### 3. 约束

- 不降 Haze/Backdrop/形变（mem-076）
- Unified 复用，禁另起菜单/底栏/弹窗
- 弹窗宽度/渐隐/破坏色铁律
- Mobile：installDebug + 手工 QA，禁 androidTest
- 版本仅 1.4.7.15；文档 README+UPGRADE（Phase 3）
- 一句话具体上下限、清缓存是否含用户标记：调用消息未给数字/清单

### 4. 风险

| 风险 | 可能 | 影响 | 思路 |
|------|------|------|------|
| 用 scrim/blur 垫对比 | 中 | 铁律失败 | 只改前景 token/icon |
| 改全局菜单象限 | 中 | 全站菜单落点回归 | 只改 SettingRow 锚点 |
| 清缓存误删收藏/订阅 | 高 | 用户数据丢失 | STOP 确认范围 |
| 收藏队列误修 cancel | 高 | 更多任务被摘 | 先锁入队/旗标/租约，再动 cancel |
| 一句话上限与速览 200 解绑 | 中 | prompt/token 截断 | 改常量须同步 max_new_tokens |
| Debug 覆盖已有偏好 | 中 | 开发者配置被冲 | 仅无键回落 vs 明示覆盖 |
| 列表动画关 placement | 中 | 违反列表动效规范 | 收起窗抑制 feed placement，不拆 animateItem |

### 5. 建议方向（产品，非技术方案）

1. **一批全交付**：8 项同 change（与「第一批」表述一致）；风险是决策点多，须本关把范围/数字问清。
2. **体验先行、数据保守**：玻璃对比+锚点+列表动画全做；清缓存默认只清可重建资讯，保留收藏/已读/订阅（若用户要「所有关联」再扩）。
3. **任务可信优先**：收藏队列与标签质量视为 P0，UI 对比同批但不以砍效果换稳定。

### 6. 待确认问题

1. surface 是否 Android 原生（无其它端）？
2. 菜单选中 icon：只改 tint，还是 filled+容器/描边？
3. 「卡片右侧上下箭头」是否即 `UnifiedMenuSettingRow`？
4. 清资讯缓存：收藏标记 / 已读 / 不感兴趣 / RSS 源 / 速览 / Coil / 向量库 是否清？
5. 端侧一句话 **上限、底线** 具体字数？是否与速览 200 解绑？
6. Debug 默认关：仅无键回落 DISABLED，还是覆盖已写入的 debug 偏好？
7. 标签除 `/` 外还禁哪些符号？
8. 菜单/底栏对比：方案 B+C 共用前景 token，还是只加强 C？

---

## 建议 change / surface

- change：`v14715-batch1-unified-ai-feed`（已立项）
- surface 建议：`mobile-native`（待 Ask）
- 不自动 capture spec

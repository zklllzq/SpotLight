---
type: Explore Notes
title: Explore — v14805-dcs-latin-word-digit-spacing
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-30T22:15:00+08:00
change: v14805-dcs-latin-word-digit-spacing
---

# Explore — v14805-dcs-latin-word-digit-spacing

输入 plan：`.cursor/plans/dcs-latin-word-digit-spacing.plan.md`  
版本授权：`1.4.8.04`/`14804` → **`1.4.8.05`/`14805`**；README + UPGRADE 本 change 刷新（mem-083）。  
`investigator: skipped` — 计划已点名核心模块；narrow graphify Q1/Q2 已收敛；Q3 因 `FeedCard` 扇出改用 grep 枚举调用方。  
`graphify_bootstrap: exists` — `graphify-out/graph.json` 已在，只 query。

## 核心问题

展示层规则不完整（英数间距、东亚语境、省略号、货币/化学/专有），且 Feed 卡用视口预热 + 滑动降级先画原文，和文章正文 sidecar 契约不一致。固定 UI 字面量仍走运行时 DCS。sidecar 与 raw 清理未完全同生命周期（Feed sidecar 尚不存在）。

## 代码事实（openspec-explore）

### 入口与规则

| 模块 | 路径 | 现状 |
|------|------|------|
| Gateway | `util/display/DisplayCopyGateway.kt` | 唯一入口（mem-058）；`formatForDisplay` / spans / article blocks |
| Formatter | `util/DisplayCopyFormatter.kt` | `isCjk` 仅汉字；`normalizeEllipsis` 一律 U+2026；`normalizeLatinOnly` 不跑间距；单位扁平表；无货币/化学/专有 |
| Cache | `util/DisplayCopyCache.kt` | `FORMATTER_VERSION = 1` |
| Coalescer | `util/display/DisplayCopySpanCoalescer.kt` | 方案 A，本轮不改结构 |

### 文章 sidecar

`data/article/ArticleDisplayCopySidecarStore.kt`：每 link 一小 JSON；`formatterVersion` + `rawBlocksFingerprint`；业务禁止 `getAll`；`deleteForLinks` 已有。  
`FeedCacheDataStore.deleteArticleBlockCaches` **已**删文章 sidecar（约 779–784）。`saveArticleBlockCache` 覆盖写前先 `deleteForLinks`。

### Feed 预热 / 降级（要拆）

- `HomeViewModel.updateFeedDisplayCopyViewport` + `DisplayCopyFeedBundle` 视口预算 / merge
- `HomeScreen` 报告可见区间
- `FeedCard`：`formattedTitle ?: displayTitleBase`；`titlePrecomputed = formattedTitle != null \|\| scrollDegraded`
- `rememberDisplayCopyState` 调用方：稍后读、关注主题、不感兴趣、AI 搜索、面板资讯/速览
- `FeedDisplayCopyViewportGuardTest` **锁的是现行预热/降级**，实现后须改锁「不再视口预热 / 不再滑动降级」

### 清理漏斗

| 路径 | 文章 sidecar | Feed sidecar（尚无） |
|------|-------------|-------------------|
| `pruneOldCache` | 经 `deleteArticleBlockCaches` 已删 | 列表移除时应删（勿绑进 `deleteArticleBlockCaches`） |
| `purgeFeedCacheLinksPastRetention` / Orchestrator | 经 `purgeArticleSideCaches` | 同上 |
| `clearArticleAssociatedCaches` / 重载 | 删正文 sidecar | **保留**（列表项还在） |
| 收藏超龄 | 非收藏才 prune | 收藏 raw 在则保留 |

### 升级弹窗

`UpgradeMigrationManager`：**无** DCS sidecar 刷新、无 `dcs_formatter_v*` 幂等键。升级分支 `delay(250)` 后跑缓存/主题等，**不能**代替最少 1s。  
`UnifiedProgressDialog` / `UnifiedImportExportProgressDialog`：`UnifiedDialogHost` + `UnifiedOverlaySurface`，**未**走 `UnifiedDialog(`；正文仍裸 `Text` + `displayCopyForUi`（与 mem-058 / 计划壳收口冲突）。`MainActivity` ~1744 挂「数据升级中」。

### 现 spec 冲突

`openspec/specs/display-copy-system/spec.md` **Sidecar upgrade recompute strategy** 写：升级后按 link **lazy** 首开重算，**禁止冷启动全库扫**。  
plan §8 写：升级窗内用 block cache + feed 缓存 **全量重写** sidecar。须 STOP 决策后 Phase 3 改 delta spec。

## graphify

- Q1 `DisplayCopyGateway/Formatter/Cache`：community 224/608/1078，收敛到 Formatter 扫描函数 + Gateway + Cache + 文章 sidecar 解析。
- Q2 `ArticleDisplayCopySidecarStore`：收敛到 Store + `FeedCacheDataStore` + Gateway `resolveArticleBlocksForUi`。
- Q3 `FeedCard`/`DisplayCopyFeedBundle`：扇出 310（卡组件全仓引用）；调用方以 grep 为准，不把玻璃/岛当本 change 范围。

## 历史记忆核对

| id | 结论 |
|----|------|
| mem-058 Gateway 唯一入口 | **已核对** — 规则只扩 Formatter；调用方仍走 Gateway；禁止 Screen 直调 Formatter |
| mem-077 弹窗宽度 | **已核对** — 进度窗收口 `UnifiedDialog` 须 `unifiedDialogCardWidth`，禁止拉满 |
| mem-001 渐隐 | **已核对** — 进度窗无长列表；若加滚动须上层遮罩 |
| mem-100 / 095 / 148 Overlay | **已核对** — 收口 `UnifiedDialog` 时保留方案 C 同窗 overlay / ModulateAlpha；禁止加回 Haze |
| mem-126 清缓存文案 | **已核对** — 本轮只扩 sidecar 删除，不改确认文案/倒计时交互 |
| mem-011 / 090 / 154 Feed | **已核对 / 不适用主路径** — 不改 sections 缓存、bootstrap lastLoaded、Coil prune |
| mem-189 列表滚动入口 | **已核对** — 废 DCS 滑动降级，不新分叉 FastScrolling |
| mem-042 禁擅自回滚 | **已核对** |
| mem-083 README/UPGRADE 全主题 | **已核对** — 1.4.8.05 条目须写规则 + Feed sidecar + 固定文案 + 清理联动 + 升级窗 |
| mem-176 四柱 bump | **不适用** — 非岛/HDR/Live 本版能力缺口 |
| mem-151 禁并行 Kotlin compile | **已核对** — Phase 5 单变体测 |
| mem-182 回归锁须有 memory | **已核对** — 新守卫须对应 memory 或 spec-drift |
| mem-180 / 181 / 188 | **已核对** — 流程；本轮无同 scene 矛盾需 Ask |
| mem-076 禁降视觉 | **已核对** — 禁止用 tint-only/关 blur 换升级窗绿 |

## 需求分析报告：DCS 展示一致性

### 1. 问题定义

用户在 Feed 滑动时看到未规范标题，停滑再跳成规范串；文章正文已 sidecar 无此问题。规则本身也漏英数/东亚/化学/专有。固定按钮文案不该为性能再预热。

### 2. 利益相关方

| 角色 | 诉求 |
|------|------|
| 读者 | 列表与正文同一套标点/空格；滑动不先原文后刷 |
| 覆盖安装用户 | 升级窗内完成展示副本刷新，最少能看见 1s |
| 维护者 | 单入口、sidecar 跟 raw 同生共死、禁止 getAll |

### 3. 约束

- raw（RSS / 块缓存 / FeedItem）不改写
- 版本用户已授权 1.4.8.05 / 14805
- Mobile：仅 installDebug + manual-qa；禁 androidTest
- 弹窗须 UnifiedDialog 壳 + 方案 C，禁止拉满

### 4. 风险

| 风险 | 可能 | 影响 | 思路 |
|------|------|------|------|
| 升级全量重写 sidecar 耗时 | 中 | 升级窗过长 | 窗内执行 + 最少 1s；按 link 枚举 raw |
| Feed miss 不回退 raw 导致空白 | 中 | 列表空标题或高度跳 | 见下节场景；STOP 未决 |
| 现 spec lazy vs plan 全量 | 高 | spec 漂移 | STOP 后 delta 覆盖 |
| 固定文案全仓改漏/误改 | 中 | 文案回归 | 范围决策 + 单测抽检 |
| 改进度窗破坏 Overlay 采样 | 中 | 首开采空 | 走 UnifiedDialog 既有 overlay，锁 mem-148 |

### 5. 建议方向（产品）

1. **一套 DCS**：规则升级 + 文章/Feed 都 sidecar + 固定文案写死（plan 已选）
2. 仅改规则、保留 Feed 预热（用户已否）
3. 仅 Feed sidecar、规则不动（用户已否）

### 6. 待确认问题

- **已选**：surface=`mobile-native`；升级 sidecar=窗内全量重写；字面量=扫 unified/business/screens 只改正则不一致项；Feed miss **分窗口**（见下节用户口径）。
- **过关**：`stop1-gate` 上次为 `revise-explore`，须再选是否 `next-critic`。

---

## Feed sidecar miss：什么场景（revise-explore）

**Miss** = 卡片要画标题/摘要时，按 link 读 Feed sidecar，结果是：没有文件、`formatterVersion` 不是当前、或 raw 标题/描述指纹对不上。此时还没有可展示的规范串。

**不是 miss**：sidecar 命中 → 直接画规范标题（滑动也不改）。文章重载只清正文 sidecar，列表项还在 → Feed 标题 sidecar 仍在。

**实现按 plan 写入后，miss 应少，但仍会碰到这些窗口：**

| # | 场景 | 为何 miss | 用户会看见什么（若仍用今天的「先原文」） |
|---|------|-----------|------------------------------------------|
| 1 | 资讯刚刷到 | `saveItems` 列表先出现，sidecar 还没落盘 | 先 raw 标题，落盘后再跳成规范串 |
| 2 | 冷启动（已落盘） | 列表先就绪，sidecar 文件待按序读入 | 从上到下读已有 sidecar；读到即画。无文件/损坏不走本行 |
| 3 | 覆盖升级 | `FORMATTER_VERSION` 1→2，旧文件作废；升级窗尚未写完该 link | 旧规范或 raw，写完再跳 |
| 4 | 标题 raw 变了 / 新译文首达 | RSS 改标题，或该侧规范串尚未落盘 | 只重算**变化的那一侧**并落盘；原文未变则原文 sidecar 不动 |
| 5 | 文件坏了 / 被单独删 | JSON 损坏或只删了 sidecar | 该卡重算前无规范串 |

**今天（未改代码）**：没有 Feed sidecar，等价于**每条都 miss**，靠视口预热 + `scrollDegraded` 用 **RSS 原文**顶上——就是「猛甩先原文、停滑再刷」的来源。本 change 要拆的就是这条。

**硬约束**：miss 时**禁止**把未格式化 raw 画上去。用户「先出内容」= **先出卡片 + 内存里已算好的规范串**，不是再画 RSS raw。

### 分窗口口径（用户 2026-08-30 书面）

| 窗口 | 用户原话 | 探索落盘（供 Critic/Propose） |
|------|----------|------------------------------|
| **upgrade**（未改） | — | 仍按假设：升级窗内按 raw 写完 sidecar 再进列表 |
| **fresh-save** | 现算规范串后就应落盘，避免二次落盘 | Gateway **算一次** → 同一份规范串 **立刻画 + 落盘一次**。禁止「先画内存、再异步另写一份、有差再刷」的二次落盘/二次刷新。禁止 raw。 |
| **cold-start** | 从上到下加速 = **读已落盘 sidecar**；刚刷到/损坏不走这套 | 冷启动只对 **已有且指纹/version 命中** 的 sidecar 按列表 **从上到下** 优先读入（先首屏），减少可感知等待；不挡 `refreshFeeds`（mem-007）、不污染 sections 缓存（mem-011）。此窗口 **不算新串、不写盘**。命中失败：无文件/新刷到 → **fresh-save**（算一次+落盘一次）；文件坏/version 不符 → **corrupt**（算一次+覆盖落盘一次）。禁止把冷启动做成全表重算。 |
| **title-translation** | 须毫秒级且**要落盘**；切原文且原文未变 → 已有 sidecar **不得改** | 原文/译文两套 formatted + 各自 raw 指纹同文件（plan §14.3）。**只切 `showOriginal`、原文 raw 指纹未变**：只换读哪一套字段，不重算、不改写已落盘的原文侧。新译文首达或译文 raw 变了：毫秒级 Gateway 算该侧 → **立即落盘该侧**，原文侧字段原样保留。原文 raw 变了才重算并落盘原文侧。禁止因切换去重写未变侧。禁止 raw 顶上。 |
| **corrupt** | 同刚刷到：现算即落盘，避免二次落盘 | 坏文件丢弃后 Gateway **算一次** → 同一份 **立刻画 + 覆盖写入一次**。禁止再走第二遍落盘再刷文本。禁止 raw。 |

**加速含义（用户强调）**：冷启动加速 = **按列表从上到下读已落盘 sidecar**（先首屏），不是冷启动全表重算。刚刷到/损坏才 **算一次 + 落盘一次**。切原文/译文：该侧已落盘且 raw 未变 → 只读字段。禁止二次落盘再刷、禁止滑动降级。

### 落盘之后再看：是否「几毫秒」（用户 2026-08-30 核对）

**对，命中已落盘 sidecar 后，列表展示不应再跑 Formatter。** 和今天 FeedCard「没预热就 `displayCopyForUi` 现算」比，热路径变成读已有规范串。

| 阶段 | 做什么 | 和每次现算比 |
|------|--------|--------------|
| 进程内已读入（冷启动从上到下 load 之后，或刚现算落盘后的内存份） | 按 link 取 formatted 字段 | **查表**，通常远小于 1ms；用户说的「几毫秒」是宽松上限 |
| 冷启动第一次读该 link 的小 JSON | 读文件 + 反序列化 | 一般也是数毫秒量级（闪存小文件）；读完进内存后，再滑回/再进列表不再读盘、不再算 |
| 今天 FeedCard 现算 | `needsFormatting` + 可能整串扫描；L1 `DisplayCopyCache`（2048）仅本进程、杀进程作废 | 单条短标题往往也很快，但滑动会叠 N 次；且没有跨进程持久，才会用 raw 降级 |

未在真机打过 sidecar 读 vs format 的数字，**不把「一定 <1ms」写成验收门槛**。产品预期：命中后无「先原文后刷」、无主线程批量现算；冷启动可感知的是 **按序读盘**，不是按序重算。

与文章正文对照：正文进页前已有 sidecar；列表 miss 用 **同入口现算**，不是另一套降级。

## 建议写入 spec / design（不自动 capture）

- 扩展 `display-copy-system`：东亚、省略号分语境、英数/货币/化学/专有、`FORMATTER_VERSION=2`
- **覆盖**「升级 lazy」为「升级窗内按 raw link 重写；新安装不扫」
- 新增 Feed sidecar 契约与清理两档
- 固定字面量 precomputed；废视口预热/滑动降级
- `UnifiedProgressDialog` 壳改 `UnifiedDialog` + DisplayText；`UpgradeMigrationMinVisibleMs=1000`

## 非范围

不改 raw；不改 U+2013 / `——` / `..`；「元」不当货币符号；`4K` 的 K 不作容量单位；不改玻璃/岛/chip 边距；不 bump 以外的版本字段。

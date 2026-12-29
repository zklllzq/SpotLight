---
type: Explore Notes
title: Explore — v14803-unified-glass-sampling-rss-hdr
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-27T01:06:00+08:00
change: v14803-unified-glass-sampling-rss-hdr
---

# Explore — v14803 统一玻璃采样 + RSS HDR/实况

## 元数据

| 项 | 值 |
|----|-----|
| graphify | exists · query 320 nodes（AdaptiveScaffold/UnifiedTopBar/LayerBackdrop 链） |
| investigator | skipped · 并行 Read/Grep 直查；模块边界已收敛 |
| explore_path | explore-then-analyst |
| branch | `feature/v14803-unified-glass-sampling-rss-hdr` |

## 核心问题

1. **性能**：每 Tab 页 `TopBarFrostedBackdropHost` 维护 2×`rememberLayerBackdrop` + hazeSource，滚动时重复录制；与滑动掉帧相关。
2. **架构分裂**：全页源 A（Scaffold）、列表区源 C（TopBar listBackdrop）、Menu 源 D（menuSampleBackdrop）并存；`GlassSampleSession` 已建但生产零调用。
3. **需求未落地**：顶栏未从脚手架统一；Menu 无顶栏/非顶栏分流；Panel/Dialog 无低于顶栏死拦截；播客/标签仍 live blur 采样；RSS P0 `ArticleMediaUrlPolicy` 不存在。

## 当前架构（摘要）

```
AdaptiveScaffold ──【全页源 A】hazeSource + layerBackdrop
  ├─ NavigationRail / 回顶 / 底栏 → 已采 A
  └─ 各 Screen
       └─ TopBarFrostedBackdropHost
            ├─ listBackdrop (C) ← UnifiedTopBar frosted 采此
            ├─ menuSampleBackdrop (D) ← 全部 UnifiedMenu
            └─ overlayContent 内含顶栏（仍在页内，非 Scaffold 浮动）

PortraitForegroundPageCaptureHost ──【前台源 B】→ Dialog/Panel 打开捕获

UnifiedDialogOverlay / UnifiedMenuOverlay → 各自 overlay 层捕获
```

**关键文件**：`AdaptiveScaffold.kt`、`AdaptiveShellChromeState.kt`、`TopBarFrostedBackdrop.kt`、`LayerBackdropFloatingChrome.kt`（`KeyTopBar` 已定义未用）、`LiquidGlassBackdrop.kt`、`UnifiedMenu.kt`、`UnifiedDialog.kt`/`UnifiedDialogOverlay.kt`、`UnifiedPanel.kt`、`GlassSampleSession.kt`/`GlassSampleBridge.kt`（仅单测）、`UnifiedButton.kt`、`UnifiedTag.kt`、`UnifiedPodcastCard.kt`、`PodcastFullScreen.kt`、`ArticleImageUrls.kt`、`ArticleContentParser.kt`、`LivePhotoOriginalBytes.kt`。

## Gap 对照（需求 vs 现状）

| 主题 | 需求 | 现状 | Gap |
|------|------|------|-----|
| A1 全页源 | 顶栏/底栏/回顶/横屏左栏同 A | 顶栏采 C；每页双 Backdrop | 顶栏挪出 Scaffold + `KeyTopBar` portal |
| A2 Dialog/Panel | 采全页源，不额外采 | 打开捕获 Page 源 ✓；内 overlay 自建 glass-on-glass | 确认内 chrome 是否算额外；统一 resolve |
| A3 Menu 分流 | 顶栏触发→D；其它→A | 全部走 MenuSample 链 | anchor 检测 + 二级同规则 |
| A4 死拦截 | Panel/Dialog 低于顶栏；横屏左栏右侧 | Menu pane 定位有；Panel/Dialog 无 | 读 `measuredTopBarHeight` + split px |
| B1 播客按钮 | 不采样，保留质感 | Solution C live blur | `UnifiedButton` tint-only profile |
| B2 标签 | 不采样 + 未选中底色 | frosted blur + 弱底色 | `UnifiedTag` Surface 分支 |
| C RSS P0 | `ArticleMediaUrlPolicy` | 不存在 | 新建 + parser/Coil 接入 |
| C RSS P1–P3 | 解析/抓取/侧车 | parser 部分已有 | 按附件分阶段 |

## 推荐实现触点（优先级）

1. `AdaptiveScaffold` + `LayerBackdropFloatingChrome(KeyTopBar)` — 唯一全页源
2.  deprecate `TopBarFrostedBackdrop` 双 Backdrop；生产接入 `GlassSampleBridge`
3. `GlassSampleSession` — 新增 `MenuFromTopBar` / `MenuFromPage` 角色
4. `UnifiedMenu` — 触发点分流 + 横屏 dead zone 强化
5. `UnifiedDialog`/`UnifiedPanel` — 布局死拦截 + 单源捕获
6. `UnifiedButton`/`UnifiedTag` — PodcastTransport / DenseTag profile
7. `PodcastFullScreen` — 移除独立 TopBar host
8. `ArticleMediaUrlPolicy`（新）+ `ArticleImageUrls` 扩展 — P0
9. 单测：`GlassSampleBridgeContractTest`、`MenuSplitPaneBackdropRegressionTest`、panel/dialog dead-zone guard

## 历史记忆核对

| mem-id | 结论 | 本 change 注意 |
|--------|------|----------------|
| mem-003 | 已核对 | B/C 双路径保持；禁 Haze 冒充 C |
| mem-076 | 已核对 | 禁 tint-only/关形变顶性能 |
| mem-118 | 已核对 | DirtyGate 仅壳层；按钮/Tag 去采样≠改 Gate 矩阵 |
| mem-099 | 已核对 | 须生产接入 Session，禁旁路 Policy |
| mem-080 | 已核对 | 禁跨 pane 边界画 blur 修贴边 |
| mem-095 | 已核对 | Dialog 禁回落 LocalOverlayBackdrop 自采 |
| mem-130 | 已核对 | Menu 锚点 Box；分流检测须兼容 SettingRow |
| mem-004/079 | 已核对 | Tag 去采样禁改边距/拆形变 |
| mem-170/173 | 已核对 | RSS/HDR 禁静默降级；视频无 HDR 角标 |
| mem-161–163 | 已核对 | 底栏岛兄弟层；禁 island 自采样 |
| mem-171 | 已核对 | Live cover 与 HDR Surface 分离保持 |

## 需求分析报告：v14803 统一玻璃采样 + RSS 媒体

### 1. 问题定义

- **核心问题**：玻璃采样源过多导致滚动期重复录制与掉帧；局部组件（播客钮、标签）不必要 live blur 加重负载；RSS 正文图受 CDN 转码劣化且缺 HDR/实况预埋。
- **来源**：用户 1.4.8.03 需求 + 附件 P0–P3。
- **紧迫性**：性能为 P0 体验；RSS 为长期预埋（9 源暂无 HEIC/HDR 正文图）。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 终端用户 | 列表滑动流畅、玻璃质感一致 | 掉帧、卡顿 |
| 开发/维护 | 单一采样矩阵可测 | 三套 Backdrop 并行、Session 未接生产 |
| 内容消费（RSS） | 将来源站高级图时客户端能展示 | CDN 缩略/转码剥 gainmap |

### 3. 约束

- 时间：单 change 含三大主题，Phase 3 须拆 task 波次（A→B→C 或并行子 spec）
- 铁律：ANR 禁降视觉/形变；chip 边距铁律；Dialog 宽度；Live+HDR 共存
- 版本：1.4.8.03 / 14803 已授权
- 测试：installDebug + manual-qa；回归单测必跑

### 4. 风险

| 风险 | 可能 | 影响 | 应对 |
|------|------|------|------|
| 顶栏挪 Scaffold 回归横屏/旋转 | 中 | 高 | KeyTopBar portal + split dead zone 单测 |
| Menu 分流误判触发点 | 中 | 中 | 显式 `MenuSampleOrigin` API |
| Dialog 自采 SIGSEGV | 低 | 高 | mem-095 拆环；禁 OverlayBackdrop 回落 |
| 去采样后质感不足 | 中 | 中 | scrim/token/未选中底色加强，非降 blur 地板 |
| RSS P0 误改 URL 破图 | 低 | 中 | fixture 单测 + 仅策略表内域名 |

### 5. 建议方向（产品策略）

1. **先收敛采样矩阵（A）** — 最大性能收益；Session 生产化为一等公民。
2. **再局部停采样（B）** — 低风险、可独立验收；与 A 同 Sprint 可并行。
3. **RSS P0 先行、P1–P3 分波** — P0 立刻减 CDN 劣化；P1–P3 按附件顺序，P3 探测脚本可 Phase 7 前 optional。

### 6. 待确认问题（STOP_1 决策进度）

| # | 问题 | 状态 | 决策 |
|---|------|------|------|
| 1 | Panel/Dialog **内** overlay chrome 是否允许 glass-on-glass 独立源 | ✅ 已锁定 | **允许**内层 glass-on-glass；打开时背后只采全页一次（`stop1-d-panel-dialog-inner-chrome: accept-assumption`） |
| 2 | 筛选行 Menu 是否算顶栏单独采样 | ✅ 已锁定 | **是**（`stop1-d-topbar-filter-menu: accept-assumption`） |
| 3 | RSS P1 块扩展 vs Sidecar | ✅ 已锁定 | **方案 B Sidecar**（`stop1-d-rss-p1-model: accept-assumption`） |

**surface**：`mobile-native`（Android 原生）

### 未决 1 大白话（Panel/Dialog 内层玻璃）

弹窗/面板打开时，**背后**那一层模糊应该只采「整页画面」一次——这是你需求里「不额外采源」的意思。

但弹窗/面板**里面**有时还有小块毛玻璃，比如：
- 弹窗里的输入框条
- 面板里嵌的可滚动 frosted 区域

这些小块如果也强行去采「整页」，技术上容易**自己采自己**（闪退/SIGSEGV，见 mem-095），所以现行架构允许：外面大卡片采全页源，**里面**小块用独立的 `LocalOverlayBackdrop` 做「玻璃上再叠一层玻璃」（glass-on-glass）。

**待你选的是**：
- **允许内层独立源（推荐）**：打开时只采全页；内部小块 glass-on-glass 照旧，不算「额外采一整页」
- **全部必须全页源**：内层也不许独立 Backdrop（实现难、自采风险高，一般不推荐）

## 未决项（STOP_1 Ask · 续）

- 未决 1：待用户选
- `stop1-gate`：上轮选 `revise-explore`，修订 explore-notes 后重 Ask

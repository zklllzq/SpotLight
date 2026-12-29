---
type: Implementation Retrospective
title: Session Memory Full — v14720
description: v14720 整段 req-to-deliver 会话操作与踩坑全量总结（Phase 7 补全）。
tags: [req-to-deliver, memory, phase-7, v14720]
timestamp: 2026-08-26T03:50:00+08:00
change: v14720-island-livephoto-article-media
---

# v14720 会话全量记忆（补全）

> 对应 `project-memory.md` **mem-156–mem-187**（含 mem-180 Phase 7 铁律）。禁止再只记 5 条候选。

## 1. 立项与范围（INIT–STOP_2）

- 四项捆绑发版：岛 / HDR 角标 / Live 全厂商 / 表+hero，缺一不得 `1.4.7.20`。
- 范围收窄：正文/全屏/表内图；**非** Feed/头像/设置；**视频永不 HDR 标**。
- Live debug：**内嵌 APK 样本**，禁资讯流偶发过关。
- QA 合同以 STOP_1/proposal 为准，非 INIT R1/R2 原文。
- critic 列 10+「可能再犯」须写入 memory，不能只留 critic-report。

## 2. 底栏岛（架构）

- Kyant `backdrop` 无岛组件；catalog `LiquidBottomTabs` 为参考。
- 外条静、岛动：外条禁 `PanelHost`/`OuterTransform`。
- 兄弟三层：外条采页 → 隐藏染色 `layerBackdrop` → 岛 `CombinedBackdrop`。
- 岛禁止做 `layerBackdrop` 子节点（SIGSEGV）。
- TAB 持久岛；非 TAB 无按压无岛，按住可拖邻项。
- `DampedDragAnimation` + 窗口坐标跟手；松手 Catalog spring；禁立刻整数 snap。
- 岛光晕用岛 shape；禁砍光晕「露邻项」。
- 方案 C 禁 Haze 冒充；外条可用 `CatalogLiquidBottomBarInteractiveHighlight`，按钮禁 `InteractiveHighlight`。

## 3. Catalog 控件

- Switch/Slider：只迁玻璃 + `DampedDragAnimation`；主题 `primary`，禁 iOS 绿/滑条蓝。
- 滑条轨道 `drawBackdrop` 自采样 → HWUI 无限递归闪退；仅 thumb 白面+gutter。
- Switch 轨道曾试改又回退；禁 `catalogLiquidSliderInactiveRail` 类自采样轨。

## 4. 文章 Live / HDR / 角标

- 检测须**原始文件字节**（`LivePhotoOriginalBytes`），非 Coil 位图。
- 单击 gallery、长按 Live；Coordinator 写死优先级。
- 角标 8.dp 并排，图内裁切；禁 Tag Popup。
- HDR 角标与 HEIC 解码分文件（`ArticleImageBlockContent` vs `LivePhotoStillHost`）。
- 预览恒走 URL（`ImageCachePersistPolicy` 预览 false）。
- Live 帧切换遵守 mem-002 crossfade。
- `orderedMediaGalleryItems` 须 walk `TableBlock`/`InlineImageSpan`。
- 表内图 hero 须 `computeHeroDisplayRect` 容器插值（mem-053）。

## 5. HDR 横屏 / 玻璃采样（会话大坑）

- `HdrGlassSampleBridge` 禁 `remember(slots)` 冻槽位；禁停 publishLayout/publishBitmap。
- 滚动期 `onGloballyPositioned` 仍 publish；`layoutSlot` 跟手。
- `ListScrollSession` 引用计数；禁布尔 setInProgress。
- `HdrGlSurfaceSafety` 仅本栏 `hostListScroll`；禁全局 session 伤邻栏 `setFixedSize`。
- Live cover `layerBackdrop` 与 HDR Surface 分离。
- 回顶走 `LayerBackdropFloatingChromePortal`；禁 Popup/全局 Shell。

## 6. 光晕松手抖动（真机）

- defer 路径 `releaseAnimProgress=0` + `deferClockUntilFirstGlow`；禁 `-1` 维持扩张。
- `showPress` 仅 `fingerDown`；禁 `awaitingFirstGlowPresentation` 重开按压。

## 7. QA / 过关

- `accept-partial-qa`：manual-qa 标未测 + STOP_6 写缺口；禁假 PASS。
- 单测 5 红（mutex/Portrait guard/overlay 计数/charset/14719 钉点）已修。
- 玻璃六件套 + 岛采样回归单测须对应 memory（mem-182）。

## 8. Phase 7 流程债（用户铁律 → mem-180/181）

- 禁止只搬运 `memory-candidates.md` 几条。
- 须读：explore、critic、retrospective、STOP 摘要、tasks、design、单测锁、会话真机。
- 与既有 mem 同 scene 矛盾 → **AskQuestion** 用户决策。
- OKF 全量 sync + index + RAG 必做。

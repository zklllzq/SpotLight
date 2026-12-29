---
surface: mobile-native
req-deliver-change: unified-panel-fade-perf-arch
---

## Context

Android Compose；底部面板由 `UnifiedPanel` + `GlobalPanelController` / `GlobalPanelHost` 承载，最大高度 `TagSelectionPanelMaxHeightFraction`（0.75）。

**用户已确认**：
- 渐隐：**溢出可滚动时**显示；**未溢出不显示**。
- 画法参考播客全屏字幕 16dp overlay；底色用面板容器色。
- `HiddenTagsPanelContent` **纳入**。
- **仅**统一面板体系；其他组件 **本次不做**。

**现状**：仅 `TagSelectionPanelContent` 有 `VerticalScrollWithFadeEdge`；`InfoSelection` / `AiInsightScope` 裸 `LazyColumn` + `520.dp`；`HiddenTags` 无滚动渐隐。

## Goals / Non-Goals

**Goals:**

- 四类 GlobalPanel 可滚动体：顶/底 16dp 渐隐，显隐规则与 `VerticalScrollWithFadeEdge` 一致。
- Lazy 列表渐隐组件化；列表 `heightIn(max)` 与壳层 0.75 对齐。
- `design.md` 架构快照：分层、热点路径、后续 change 建议。

**Non-Goals:**

- 非统一面板的一切 UI（含播客全屏字幕区本身）。
- `AppContainer` / `MainActivity` 大规模拆分。
- 渐隐「常驻」于短内容（用户明确拒绝）。
- 版本号变更（须用户授权）。

## Decisions

### D1 — 显隐：可滚动时才显示（对齐 VerticalScrollWithFadeEdge）

**选择**：`canScrollBackward` / `canScrollForward`（或 ScrollState 等价条件）为 true 时绘制遮罩。

**理由**：用户确认未溢出时不显示。

### D2 — 画法：播客式 16dp overlay，面板底色

**选择**：`Box` 叠层 + `Brush.verticalGradient` + `pointerInteropFilter { false }`；与 `VerticalScrollWithFadeEdge` 相同结构，可复用/抽取 `VerticalScrollFadeOverlay`。

**理由**：遵守 chip 铁律（非 DstIn）；视觉对齐播客。

### D3 — Lazy：`LazyColumnWithFadeEdge`

入参 `LazyListState`、`backgroundColor`；内部 `LazyColumn` + 条件 overlay；显隐用 `listState.canScrollBackward/Forward`。

### D4 — 高度：删除 `520.dp`

`rememberUnifiedPanelScrollableMaxHeight(fixedAboveScrollDp)` 基于窗高 × 0.75 − header 区。

### D5 — HiddenTags：`VerticalScrollWithFadeEdge` + 高度上限 + `FlowRow`

### D6 — 范围守卫

实现与 manual-qa **仅**触及 `UnifiedPanel.kt` 内 PanelContent 与共享渐隐组件；不改 `PodcastFullScreen` 等。

### D7 — 架构交付

`design.md` 增加「架构快照」章节（ASCII、Flow 热点、候选 change）；**本 change 不写** AppContainer 拆分代码。

## Risks / Trade-offs

- **[HiddenTags + UnifiedMenu 层级]** → 遮罩不拦截触摸；验菜单弹出时视觉。
- **[Info 小/大列表双路径]** → manual-qa 两条都要测。
- **[Tag 与其他面板渐变像素差异]** → 统一抽取 overlay 绘制函数。

## Migration Plan

1. 渐隐逻辑测试 + overlay/Lazy 包装器
2. 迁移 Info / AiInsight / HiddenTags；校验 Tag 仍符合 D1
3. manual-qa 四类 Panel
4. 无数据迁移

## Open Questions

- ~~架构快照是否需附带 rememberCachedFeedItems~~ → **用户确认：Task 5.1 本版本必做**

## 架构快照（本 change 交付）

```text
MainActivity ─ GlobalPanelHost / 导航 / 播客全屏
ui/screens/* + *ViewModel
ui/components/Unified*
AppContainer（DataStore、Repository、LLM、推理 lane）
```

**热点**：巨型 Screen 重组；面板 `cachedItemsFlow` 重复订阅；`UnifiedPanel` 展开 fraction 与列表滚动叠加。

**后续 change 候选**（不在本次）：`AppContainer` 模块边界、`MainActivity` 状态收敛、冷启动与列表帧率基准套件。

## 测试覆盖图

| 项 | 自动化 | 手工 |
|----|--------|------|
| 渐隐显隐条件 | `VerticalScrollFadeLogicTest` 或等价 | 四类 Panel 溢出/不溢出 |
| Lazy 包装 | 同上 + 集成目检 | 资讯/速览长列表 |
| HiddenTags | — | 多标签 + 长按菜单 |
| 范围 | — | 确认播客全屏/其他页未改 |

## 统一审计报告

> 分支：main | 更新：2026-06-23

### 一句话结论

计划可实施：范围、显隐规则与用户三次确认一致；Lazy 包装 + 四类 Panel 迁移路径清晰；架构仅文档交付边界明确。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 需求与方案已澄清 |
| 0B health | SKIP | 未跑全量 health |
| 1 CEO | SKIP | 用户路径优先交付 |
| 2A design-consultation | SKIP | 沿用 Unified + 播客 overlay 画法 |
| 2B plan-design-review | DONE | 溢出才显隐、仅统一面板、HiddenTags 纳入 |
| 3 eng-review | DONE | TDD tasks、范围守卫、双路径 Info 面板 |
| 4 investigate | SKIP | greenfield UI |

### 你已确认的决定

- 渐隐：**溢出可滚动时**显示 16dp overlay；**未溢出不显示**
- 画法：播客字幕式 overlay；面板底色非播客 surface
- HiddenTags **纳入**；**仅** UnifiedPanel 体系
- surface：`mobile-native`
- 架构：本 change **文档快照**，不拆 AppContainer

### 待你决定

- ~~可选 Task 5.1~~ → **用户确认：本版本必做 `rememberCachedFeedItems`**
- 版本 1.4.6.15 bump 是否与本 change 一并提交（须书面授权）

### 专业修改摘要

- proposal NOT in scope 与 spec「非面板 UI 不改」双重守卫
- D1 与用户「不接受短内容淡边」一致；Tag 面板为对齐而非改常驻
- manual-qa 须含溢出/不溢出各一例

### 设计维度速评（2B，0–10）

| 维度 | 分 | 备注 |
|------|-----|------|
| 一致性 | 8 | 与 VerticalScrollWithFadeEdge 显隐 + 播客画法 |
| 范围清晰度 | 9 | 用户三次收窄范围 |
| 可测性 | 8 | 显隐可单元测；HiddenTags 靠 manual |
| 可落地性 | 8 | 不改铁律边距 |

### 明确不做（NOT in scope）

- 播客全屏、非 GlobalPanel 的一切渐隐
- AppContainer / MainActivity 大重构
- androidTest；未授权版本 bump

**VERDICT:** 可实施（DONE_WITH_CONCERNS — 可选 Task 5.1、版本号）


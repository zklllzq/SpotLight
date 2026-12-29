---
type: Explore Notes
title: Explore — v14707-glass-pipeline-arch
description: Phase 1 探索结论（req-to-deliver）。对照 plan：层级/采样矩阵固化 + GlassSampleSession 收敛。
tags: [req-to-deliver, explore, phase-1, liquid-glass, frosted]
timestamp: 2026-07-11T17:20:00+08:00
change: v14707-glass-pipeline-arch
---

# Explore — v14707-glass-pipeline-arch

## 元信息

| 项 | 值 |
|----|-----|
| project_root | `/Users/kevincheung/Desktop/Cursor/LightSpot` |
| change | `v14707-glass-pipeline-arch` |
| plan | `~/.cursor/plans/玻璃管线架构收敛_36248230.plan.md` |
| path | `explore`（INIT） |
| graphify_bootstrap | **exists**（未跑 bootstrap） |
| investigator | **used** — 大仓 + 采样链需收敛到入口文件 |
| version_bump | **true** — STOP_1 授权 bump 到 **1.4.7.07** |
| surface | `mobile-native`（Android Compose） — STOP_1 决策 |
| scope | **L1 Session + 矩阵先做**；L4 `UnifiedInteractiveChromeHost` 接线**另 task** — STOP_1 `l1-then-l4` |

## graphify query 摘要

- 命令：`graphify query "liquid glass frosted haze backdrop LiquidGlassBackgroundLayer UnifiedInteractiveChrome …"`
- 结论：相关社区落在 `LiquidGlassBackgroundLayer` / `FrostedChrome` / `UnifiedGlassSurface` / `LiquidGlassBackdrop` / `UnifiedInteractiveChrome` / `UnifiedTopBar` / `UnifiedMenu` / `UnifiedPanel` / Button Capsule·Circle
- 噪声：query 命中 decompiled/Sample 杂节点；有效入口以上表为准

## 核心问题

1.4.7.06 **视觉采样已正确**，但「谁在谁上面 / 谁采谁的背后」未成可测试架构契约；L3 绘制已统一，L1 采样仍多 Local + 十余 `resolve*`；L4 `UnifiedInteractiveChromeHost` 零生产调用。掉帧会让正确采样看起来弱。须先固化矩阵，再 Session 收敛且**不改矩阵语义**；禁降视觉；玻璃禁订阅推理。

## 调用链（ASCII）

```
MainActivity (LocalLiquidGlassEnabled, pageHaze, shell, Menu z94, Dialog z96)
  └─ AdaptiveScaffold [Page: hazeSource + layerBackdrop]
  └─ TopBarFrostedBackdropHost [TopBarList + MenuSample 双源；条在源外]
  └─ consumers → resolve*(散落) → LiquidGlassBlurBackendPolicy
       → LiquidGlassBackgroundLayer (B hazeEffect / C Backdrop)
  └─ press: OuterTransform / Elevate z95 / ClipEscape（Host 未接线）
```

## 与 plan 对照

| plan 目标 | 现状 | 差距 |
|-----------|------|------|
| §A–D 层级+采样矩阵入库 | 注释+plan 有，openspec 未锁 | 须 spec + 角色单测 |
| GlassSampleSession | 无 | FrostedChrome + Backdrop + GlassSurface 三处 resolve |
| L3 唯一绘制 | **已有** LiquidGlassBackgroundLayer | 保持 |
| L4 Host 唯一编排 | Host 仅定义 | Tag/Button 内联分叉 |
| 推理解耦 | **已解耦**（UiPerformanceCoordinator 单向让路） | 扩保护窗≠玻璃降级 |
| 不改矩阵语义 | 视觉 OK | 收敛须行为等价 |

## 历史记忆核对

| mem | 结论 |
|-----|------|
| mem-003 B/C 分派 | **已核对** — 本 change 须保持 |
| mem-004 chip 边距 | **已核对** — 禁改边距修裁切 |
| mem-067 底栏 Haze | **已核对** — BottomBar 优先；禁根级包底栏 |
| mem-076 ANR 禁降视觉 | **已核对** — 性能只走架构/错峰 |
| mem-079 Tag 禁 Popup | **已核对** — Host 收敛不得回 Popup |
| mem-080 禁跨 pane 画 blur | **已核对** |
| mem-081 面板拖拽保玻璃 | **已核对** |
| mem-039 根注入开关 | **已核对** |
| mem-070 chrome physics | **已核对** |
| mem-092 BlurBackendPolicy | **已核对** — L2 保留 |
| mem-093 Backdrop Locals | **已核对** — Session 包装而非抹平角色 |
| mem-051 overlay 单管线 | **已核对** |
| mem-095 Dialog 自采环 | **已核对** — 矩阵须保留防环 |
| mem-002/020/021 等非玻璃 | **不适用** |
| 流程偏好 § | **不适用**（空） |

## 风险（探索级）

| 风险 | 影响 | 缓解意向 |
|------|------|----------|
| Session 收敛改坏采样语义 | 视觉回归 | 矩阵单测锁角色；薄委托后删重复 |
| Host 收敛 Tag/Button 大 diff | 按压回归 | 铁律四件套 + 分步 |
| 扩 uiPerformanceProtected | 误伤 PreVec | 仅浮层/横滑窗；不碰玻璃参数 |
| 未 bump 版本 | 与「1.4.7.07」语境落差 | **已解**：STOP_1 授权 bump 到 1.4.7.07 |

## 建议 change surface

- **capability**：扩展既有 `liquid-glass-rendering`（+ chrome 采样 Session / ZBand）
- **surface**：`mobile-native`
- **建议下一步**：`next-critic`

## 待确认问题

1. ~~surface 是否确认 `mobile-native`~~ **已定**：`mobile-native`
2. ~~版本是否本 change 授权 bump 到 1.4.7.07~~ **已定**：bump 到 1.4.7.07
3. ~~Session 收敛范围~~ **已定**：`l1-then-l4`（L1 Session+矩阵先做，L4 Host 接线另 task）

## STOP_1 决策落盘

| 决策 | 值 |
|------|-----|
| `stop1-d-surface` | `mobile-native` |
| `stop1-d-version` | `bump-14707`（授权 bump 到 1.4.7.07） |
| `stop1-d-scope` | `l1-then-l4`（L1 先，L4 Host 另 task） |
| `stop1-gate` | `next-critic`（revise 后过关） |
| revise 动作 | `apply-decisions-only`（已写回本文） |

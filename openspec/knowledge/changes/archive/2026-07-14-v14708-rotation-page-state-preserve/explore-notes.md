---
type: Explore Notes
title: Explore — v14708-rotation-page-state-preserve
description: Phase 1 探索结论（req-to-deliver）。旋转页面内状态保留通用机制 L2/L3/L4。
tags: [req-to-deliver, explore, phase-1, rotation, adaptive]
timestamp: 2026-07-13T23:40:00+08:00
change: v14708-rotation-page-state-preserve
---

# Explore — v14708-rotation-page-state-preserve

## 元数据

| 项 | 值 |
|---|---|
| plan | `~/.cursor/plans/l2_page-state_rotation_preserve_bbb3a8c6.plan.md` |
| 交付版本 | 1.4.7.08 / versionCode 14708 |
| surface | mobile-native |
| graphify_bootstrap | exists（跳过 bootstrap） |
| investigator | used — 大仓 + plan 需对照 10+ 模块路径 |

## 需求摘要（来自 plan）

旋转 `configChanges` 不重建 Activity，但 L2/L3/L4 在竖屏 overlay 与横屏右栏**两套互斥 Compose 子树**间整页 dispose/remount。主列表 `LazyListState` 已 hoist；丢失的是页面内状态（筛选行 scroll、选中态、Flow 空初值闪空、重挂 animateItem 重排、背板闪）。

**方案**：五机制 A–E + freeze 时长补足；**不动**路由/父子级架构；播客全屏排除。

## 根因与数据流（ASCII）

```text
[竖屏 !useNavigationRail]                    [横屏 useNavigationRail]
  MainActivity overlay zIndex 4                  LightSpotHomeTabPagerLayers 右栏
  PortraitForegroundPageCaptureHost              AdaptivePaneAnimatedContent(Replace)
  AnimatedVisibility per L2 subPage              同 Screen 另一实例
        │                                              │
        └──────── configChanges 旋转 ──────────────────┘
                    整页 dispose + remount
                    LazyListState(saveable) 保留 ✓
                    页面内：筛选/Tag行scroll/Flow初值/presented ✗
```

## graphify query 结论

起点：`SettingsSubPageRemountMemory`、`ArticleHeavyContentGateMemory`、`l3`  
命中社区 3543（RemountMemory）与 764（ArticlePaneHost / HeavyContentGate）强关联；`markPresented` / `isPresented` / `onOpenSubPageChanged` 为现有 presented 模式入口。

## 代码现状 vs plan 机制

| 机制 | plan 目标 | 现状 | 差距 |
|------|-----------|------|------|
| A RotationPageStatePreserver | 层级无关 pageKey 状态包 | `SettingsSubPageRemountMemory`（L2 专用）+ `ArticleHeavyContentGateMemory`（L3 文章） | 未统一；RemountMemory 已 uncommitted 局部补丁 |
| B RotationDataBootstrap | `collectAsStateWithBootstrap` | 各 Screen 私有 bootstrap object（Topic/ReadLater/NotInterested/MyAiProfile） | 未抽象 |
| C shouldResetSelection | UnifiedListAnimations 纯函数 | 各 Screen 手写 `*Settled` + `suppress*EmptyFlash` | 未统一 |
| D 重挂动画抑制 | `LocalHomeFeedSkipInitialListAnimations` + presented | 四 L2 页局部；MyAiProfile 480ms 特例 | 需通用化、去 480ms |
| E scroll hoist | Tag 行 + 播客文章 namespace | L2 LazyColumn 已 hoist；Tag 行未接；播客 `home:article_pane` vs `podcast_child:article_pane` 双轨 | Tag 行 + 播客统一 |
| freeze | beginFreeze 32ms → max(32, ORIENTATION_MS)+2帧 | `OrientationTransition.kt` L73–80 仍 32ms | 待改常量 |

## 关键文件与行号

| 模块 | 路径 | 要点 |
|------|------|------|
| RemountMemory | `ui/adaptive/SettingsSubPageRemountMemory.kt` | L13–54；MainActivity L491–493 |
| Heavy gate | `ui/article/ArticlePaneHost.kt` | L28–47, L58–110 |
| Scroll states | `ui/adaptive/AdaptivePaneScrollStates.kt` | settings:* / home:article_pane / podcast_child:article_pane |
| Freeze | `ui/adaptive/OrientationTransition.kt` | beginFreeze L73–80；ORIENTATION_MS=380 NavTransitions L29 |
| Tag 行 | `UnifiedTopBarFilterTagRow.kt` L46–49 | 支持 listState；Topic/ReadLater 未传入 |
| L3 推理 | `InferenceTaskListScreen.kt` L1649–1710 | historyRecords bootstrap 待补 |
| 播客文章双轨 | MainActivity L673–677 vs L1671；PagerLayers L924–931 vs L1107–1116 | 竖横屏不同 scroll key |

## L2 四页现有补丁（待收编）

- **TopicClassification**：RemountMemory 筛选态 L503–511；remount skip motion L468–483；heavy gate L723–752
- **ReadLater**：ReadLaterScreenBootstrap；分类 RemountMemory L200–205；placement skip L249–265
- **NotInterested**：NotInterestedScreenBootstrap；placement skip L171–188
- **MyAiProfile**：MyAiProfileCachedFeedBootstrap；480ms skip 动画 L126–132

## 硬边界核对（plan）

| 约束 | 探索结论 |
|------|----------|
| 不动 MainActivity/PagerLayers 路由 | ✓ 方案仅 Screen/adaptive 层接线 |
| 不动 key(orientation) Haze/Backdrop | ✓ freeze 只改等待时长 |
| 不动 chip 边距 | ✓ 机制 E 只 hoist scroll state |
| 不为 ANR 降 blur/形变 | ✓ 无视觉降级路径 |
| 播客全屏排除 | ✓ expandedPodcastEntry 不接入 |
| PortraitForegroundPageCaptureHost | 本会话已修 L2 动画（active 路径）；**不在本 change 路由改动范围** |

## 历史记忆核对

| mem | 判定 | 说明 |
|-----|------|------|
| mem-004 chip 边距铁律 | 已核对 | 本 change 不改 padding/margin |
| mem-042 禁止擅自回滚 | 已核对 | 收编 RemountMemory 委托，非 restore |
| mem-056 TDD 同步 | 已核对 | gate/preserver/bootstrap 须同 task 单测 |
| mem-076 ANR 禁降视觉 | 已核对 | freeze 仅时长，不降 blur |
| mem-083 UPGRADE 全摘要 | 已核对 | 1.4.7.08 须覆盖五机制全文 |
| mem-099–101 glass pipeline | 不适用 | 本 change 不碰 GlassSampleSession |
| mem-020/021 AI 速览 | 不适用 | |
| mem-039 LocalLiquidGlassEnabled | 已核对 | 子树禁止 provides 覆盖 |
| mem-094 feed warmup | 待确认 | D 机制 `LocalHomeFeedSkipInitialListAnimations` 与 Feed 冷启动交互需 Phase 5 单测锁 |

## 风险

| 风险 | 可能性 | 影响 | 缓解 |
|------|--------|------|------|
| 收编 RemountMemory 破坏 L2 动画/Dialog 采样 | 中 | 高 | Host active 路径已稳定；A 只委托不删 API |
| bootstrap lastValue 与 DataStore 真值漂移 | 中 | 中 | collect 时同步更新；单测锁 initial |
| freeze 延长误伤交互 | 低 | 中 | 只改无动画路径 + 2 帧；真机回归资讯/播客 |
| 播客 scroll namespace 统一影响竖屏 overlay 路径 | 中 | 高 | 只改 saveable key，不动 pushToStack 路由 |

## 建议 change 结构（Phase 3 输入）

- capabilities：新增或扩展 `app-architecture-snapshot`（adaptive 旋转状态）+ 触达 Screen 的 delta
- tasks 顺序：A→B→C 单测 → D/E → freeze → wire L2 → wire L3/L4 → verify → version/docs

## 待 STOP_1 决策

- surface：`mobile-native`（Android Compose 已确认）
- version bump：plan 已授权 1.4.7.08

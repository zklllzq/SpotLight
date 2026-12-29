---
type: Explore Notes
title: Explore — v14802-unified-list-scroll-arch
description: Phase 1 探索结论（req-to-deliver）。结合 list_scroll_architecture plan（1B/2B）。
tags: [req-to-deliver, explore, phase-1, list-scroll]
timestamp: 2026-08-26T06:37:00Z
change: v14802-unified-list-scroll-arch
---

# Explore — v14802-unified-list-scroll-arch

## 需求锚定

- 资讯 / 设置 / 播客列表滑动「一顿一顿」；要系统性架构优化。
- 用户锁定：**1B** 不动 `UiWidthDensity`；**2B** 顶栏玻璃滑动期全精度跟手（不 hold）。
- 版本 bump：**1.4.8.02** / versionCode **14802**（用户明示）。
- Plan：`~/.cursor/plans/list_scroll_architecture_86654f3b.plan.md`

## investigator / graphify

| 项 | 值 |
|----|-----|
| `investigator` | **used** — 大仓；收敛 Settings/MainActivity/UnifiedCard 调用点 |
| `graphify_bootstrap` | **exists** — 跳过 bootstrap；`graphify query` 命中 HomeScreen / PodcastScreen / SettingsSubpageLazyScaffold / TopBarFrostedBackdropHost / LightSpotApp / UnifiedPanel 等（BFS 广，核心入口清晰） |

## 现状事实（代码）

### 已落地（会话内，待本 change 收编/守卫）

- `HomeSnapshotDrawMode.DirectDraw`：正常滚动只 `drawContent()`（`MainActivity.kt` ~998）
- 离屏资讯 `composeHomeTabLayer` / `homeTabKeepAlive`（`LightSpotHomeTabPagerLayers.kt`）
- 播客 `ProvidePodcastListScroll` + 卡池 + 恒 snap animateItem
- 资讯去掉滚动期 `setUiPerformanceProtected`；`UnifiedCard` **已不读** `LocalListScrollInProgress`

### 缺口

| 列表 | FastScrolling | 卡池 | 备注 |
|------|---------------|------|------|
| 资讯 | 有（NewsFeedListScroll） | 有 | 应收编统一入口 |
| 播客 | 有（PodcastListScroll） | 有 | 同上 |
| **设置主列表** | **无**（`SettingsScreen.kt:81` 裸 LazyColumn） | **无** | 竖屏三 Tab 之一 |
| 设置子页 Lazy | 有（`:224`） | 无统一 API | 换统一入口 |

### Tab 壳

- `nestedScroll` → `handleToolbarScrollByDy` **仍写** `toolbarVisibleState`
- `toolbarVisible` 读后 **未驱动** `portraitBottomTabScrollVisible`（dead）→ 三 Tab 滚动仍可能逼大树重组
- `HomeScreen.onToolbarScrollDelta` **从未 invoke**

### 顶栏玻璃（2B · 本轮不改采样策略）

- 各页 `TopBarFrostedBackdropHost`：`hazeSource` + 方案 C `listBackdrop`；滑动期全精度跟手（用户 2B）

## 目标架构（与 plan 对齐）

1. **`ProvideUnifiedListScroll`**（`ui/unified/`）：FastScrolling + 可选卡池；禁滑动起停 `setUiPerformanceProtected`；禁慢滑翻整表 card motion
2. 资讯/播客薄封装；Settings 主列表接入 + 卡池；子页 Lazy 换统一入口
3. 收敛 nestedScroll / toolbarVisible 无效写读
4. 单测守卫 + ANR 四件套；installDebug；version 1.4.8.02

## 明确不做

- 改 `360/sw` 密度
- 顶栏玻璃 hold / 降采样 / tint-only
- 关 Haze、拆按压形变、滑动关可见卡内 glass

## 历史记忆核对

| mem-id | 结论 |
|--------|------|
| mem-076 / ANR 视觉铁律（rules） | **已核对** — 本 change 禁止去 Haze / tint-only / 拆形变 |
| mem-003 / mem-092 / mem-093 液态玻璃 B/C | **已核对** — 卡池与采样角色须走既有 Dispatch/Locals |
| mem-067 底栏 haze | **已核对** — 不改底栏 haze 架构；只清 dead toolbar state |
| mem-099 GlassSampleSession | **已核对** — 不旁路 Policy；本轮不改顶栏采样频率（2B） |
| mem-101 uiPerformanceProtected | **已核对** — 列表滚动禁再打保护窗逼整树；PreVec 错峰另议 |
| mem-007 / mem-013 / mem-006 / mem-094 feed | **已核对** — 资讯滚动不破坏冷启 defer / cover coordinator |
| mem-033 LazyColumn key | **不适用** — 本轮不改播客/设置 key 模型 |
| mem-078 弹窗滚动按压 | **不适用** — 非 Dialog 主路径 |
| mem-113 panel symmetric motion | **不适用** — 非 ModalBottomSheet hide |
| mem-029 capability userStop | **不适用** |

## 风险

| 风险 | 缓解 |
|------|------|
| 统一入口误伤 BackToTop Lite | 资讯保留 session 参数薄封装 |
| 清 toolbar nestedScroll 改坏底栏 | 验收：竖屏底栏仍按现有 `portraitBottomTabScrollVisible`；不恢复 scroll-hide 除非单独立项 |
| Settings 卡池增加首帧成本 | 仅方案 C 建池；方案 B 短路 |

## 建议 surface

`mobile-native`（Android Compose；仅 installDebug + manual-qa）

## 未决问题

- Column+`verticalScroll` 设置子页是否本轮挂滚动桥：**建议 defer**（主攻 Lazy 主列表）
- 会话内未提交的 DirectDraw/播客池改动：**建议本 change 收编进同一 diff + 守卫**，不另开 change

# STOP_1 — 探索摘要

## 一句话

资讯/设置/播客共用列表滑动卡顿：统一 `ProvideUnifiedListScroll`，补齐设置主列表 FastScrolling+卡池，清掉 dead toolbar nestedScroll 写；**不动密度、不降顶栏玻璃跟手采样**。

## 核心问题 / 约束 / 风险

- 问题：三 Tab 列表滑动一顿一顿（体感；log 少 Davey）
- 约束：1B 密度不动；2B 顶栏全精度；ANR 禁去 Haze/tint-only/拆形变；version **1.4.8.02**
- 风险：清 toolbar 写勿误伤底栏；统一入口保留资讯 BackToTop Lite

## graphify

`graphify_bootstrap: exists`；query 命中 HomeScreen / PodcastScreen / SettingsSubpageLazyScaffold / TopBarFrostedBackdropHost / LightSpotApp 等。

## investigator

used — Settings 主列表确认仍缺 ProvideFastScrolling；toolbarVisible dead；UnifiedCard 已不读 LocalListScrollInProgress。

## 建议 change / surface

- change：`v14802-unified-list-scroll-arch`（已建）
- surface：`mobile-native`

## 未决

1. 非 Lazy 设置子页滚动桥 → 建议 `defer`
2. 工作区已有 DirectDraw 等 → 建议本 change 收编

## 产出路径

- `openspec/changes/v14802-unified-list-scroll-arch/explore-notes.md`
- `openspec/changes/v14802-unified-list-scroll-arch/.req-deliver-state.json`
- plan：`~/.cursor/plans/list_scroll_architecture_86654f3b.plan.md`

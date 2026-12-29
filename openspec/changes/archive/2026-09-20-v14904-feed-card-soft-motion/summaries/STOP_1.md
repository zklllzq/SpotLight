# STOP_1 全文 — v14904-feed-card-soft-motion

**写入时间**：2026-09-19  
**phase**：1  
**change**：v14904-feed-card-soft-motion  
**state**：`openspec/changes/v14904-feed-card-soft-motion/.req-deliver-state.json`  
**G1**：本文件为总结轮 A 落盘全文；聊天仅 lite。本关未 Ask。

## explore-notes 可读摘要

资讯卡进出现在淡出只有 100ms，显得生硬。拟只改资讯卡列表：入场加长淡入上滑、退场缩小淡出、新卡错开；位移继续有回弹。首页和搜索仍是同一列。已经向下滚过再进搜索，继续瞬间到位，不套回顶动画。AI 全量结果和专题「查看更多」现在没有列表项进出动画，要补上。版本目标 1.4.9.04，无存储变化，动效进包后再写说明。HomeScreen 已经顶满行数上限，规格只改现有动效文件。

## graphify

`graph.json` 已存在。query 指向：`HomeFeedListItemAnimations.kt`（场景机与时长）、`HomeFeedLazySection`（同一列）、`HomeSearchListScenePolicy`（进搜索是否瞬间回顶）、`NewsFeedListScroll.kt` 的 `newsFeedAnimateItemModifier`。回顶一次 380ms 的所有者是统一回顶滚动，不是滚动快照仓库。

## investigator

已用。大仓，且画布点名文件超过 5 个。结论与上表一致；`AiSearchResultScreen` / `TopicHeapArticlesScreen` 未挂 `animateItem`。

## 建议 change / 形态

资讯卡列表柔和档 / 手机 App。

## 未决问题（当前生效）

1. 工作区未提交的冷启动 / 分流改动，要不要并进这一版？建议：不并进。  
2. 本版不改岛 / 高动态范围角标 / 实况，能不能仍升到 1.4.9.04？建议：可以，因为没碰那几面。

## 拟写入的文件路径

不写方案文件。

## 产出路径

- `openspec/changes/v14904-feed-card-soft-motion/explore-notes.md`  
- `openspec/changes/v14904-feed-card-soft-motion/summaries/STOP_1.md`  
- 规格画布（未改）

## 本关未做

未改应用代码；未 bump 版本；未写 proposal/design/tasks。

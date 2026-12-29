---
type: Implementation Retrospective
title: Implementation — v14904-feed-card-soft-motion
description: Phase artifact (implementation-retrospective.md) for change v14904-feed-card-soft-motion.
tags: [req-to-deliver, implementation, phase-5, v14904-feed-card-soft-motion]
timestamp: 2026-09-20T07:13:12Z
change: v14904-feed-card-soft-motion
---
# Implementation Retrospective

## Bug 修复链

- hold 窗丢 incoming → 尝试1：只改 SideEffect 覆写 held（仍等下一帧）→ 最终：`homeFeedShouldReplaceMotionHold` 在本帧用 incoming 替换 enter/leave/stay，并重开 holdSeq。
- 错开按整列下标 → 最终：`homeFeedNewEnterRankByKey` 只给本批新 key 编号，步长 45ms、最多 8、封顶 315ms。
- 离开项无 0.94 → Compose `animateItem` 无 scale API → 最终：`ListItemMotionSpecs.exitScale` + `newsFeedAnimateItemModifier` 同一条链 `graphicsLayer`；禁止 SoftEnterCard。
- 两页无进出 → `AiSearchResultScreen` / `TopicHeapArticlesScreen` 挂同一 `rememberHomeFeedListMotionPolicy`（`firstAppearanceIsEnter = true`）。
- 源站验证 tip 倒计时不消：用户打开后正文已出，tip 仍倒数。现象：tip 跟任务倒计时走，不跟「全文已在」。根因：页内仍等解锁任务结束。最终：`holderFullText` / `preloadedBlocksIsFullText` 收口。勿再为 tip 加旁路开关。
- 异常组先闪 RSS 再变 DCS：`formattedTitles` 把 `item.title` 塞进组成员。最终：只认 sidecar/快照里与原文不同的 DCS；Factory/peek 不再 `fillFromDisk`。勿再为组成员补原文当预计算标题。
- 修完 DCS 后冷启动 +30–50ms：Factory/peek 同步读 sidecar。最终：关键路径只保留快照内存标题；落盘后用列表索引补。勿再把 sidecar 填盘挡在 Splash 前。

## 组件回归风险

- `HomeFeedListItemAnimations` · 时长/错开/打断 · 其它列表仍走 `ListItemPlacementAnimationSpec` 320ms · 只改资讯卡所有者。
- `ListItemMotionSpecs.exitScale` 默认 1f · 其它 `ListItemMotionSpecs(...)` 调用不变。
- 专题 L2 回顶 · 本版不关 `enableFarPreJump`、不加 `BackToTopNearTopLiteWarmup`。
- HomeScreen 行数仍 1071 · 接线未进该文件。
- 播客 / 推理空态 · 为柔和进出把空列表卸掉会闪 · 空态叠在仍挂着的 `LazyColumn` 上，禁止卸成空 Box。
- 稍后阅读切分类 · 一律回顶会把已上滑位置清掉 · 只在已在列表起点时钉回 index 0。

## 反复修改与试错

- 冷启动第一次无入场保持 `previous == null` + `freezeToIdle`；L2 首次用 `firstAppearanceIsEnter` 与首页冷启动分开。勿再把首页第一次当成全表 enter。
- 卡顿不得关玻璃/回弹/改 chip 边距。禁降视觉四件套已绿。

## 最终行为

- 新卡 450ms 淡入 + 短位移；离场 300ms 淡出 + 缩到 0.94；留下的卡 MediumBouncy。
- 新编号最多 8 张错开，其余与第 8 张同时到。
- 搜索最新 key 立刻打断 hold；已滚动进搜索仍 instant snap，380ms 回顶不动。
- 全量结果与查看更多同一档。关注主题、稍后阅读、推理、播客、RSS 订阅列表同一柔和档。
- 14904 有存储变化：`selected_source_filter` 增加 `selected_date_labels`；冷启动首页日期筛选仍回到全部。
- 组成员标题走 DCS 快照/索引，禁止 RSS 原文预计算闪一下。

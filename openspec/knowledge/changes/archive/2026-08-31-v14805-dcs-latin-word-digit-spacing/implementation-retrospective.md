---
type: Implementation Retrospective
title: Implementation — v14805-dcs-latin-word-digit-spacing
description: Phase artifact (implementation-retrospective.md) for change v14805-dcs-latin-word-digit-spacing.
tags: [req-to-deliver, implementation, phase-5, v14805-dcs-latin-word-digit-spacing]
timestamp: 2026-08-30T16:19:06Z
change: v14805-dcs-latin-word-digit-spacing
---
# Implementation Retrospective

## Bug 修复链

- 译文进页跳、列表仍原文 | 尝试1：进页再算译文块 | 最终：文章 sidecar 同文件存译文块；列表 sidecar 存译文标题；未就绪不回退原文块 | 轮数：2
- 冷启动 Feed 卡空标题闪几秒 | 尝试1：收集里先扫全部译文分片再读 sidecar、整表替换 | 最终：预热注入首屏标题；合并；首屏只读；译文补写挪到上屏后 | 轮数：2
- 用户觉得读盘慢于旧先原文 | 尝试1：按条开 JSON | 最终：进程内表 + `_list_titles.json` 一次读；滑动查表，禁止先原文 | 轮数：1

## 组件回归风险

- FeedCard / HomeViewModel displayCopy：整表替换会抹掉已画标题；须合并。
- 冷启动 bootstrap 与 FeedCache 各持一份 Store 时内存表不共享；列表索引文件是跨实例准绳。
- 清资讯缓存：只扩删副本，确认短文案与倒计时不动（mem-126）；勿动 Coil（mem-154）。
- 圆钮玻璃/阴影须与胶囊同源（BackgroundLayer + Foreground；顶栏 floating / 卡内 0.5dp）。圆钮平台阴影须 `clip=true`，禁止再走径向软阴影另起一套，也禁止为对齐去关 blur / 关按压形变。

## 反复修改与试错

- 用户否决「没差异就不读副本」：收益肉眼不明显，卡片 miss 易空标题。
- 用户否决「滑动冻标题表」：会挡住译文/补读/刷新等该更新的信息。

## 最终行为

- Feed 卡只画已落盘或进程内表的规范标题，禁止先原文。
- 列表热路径查内存表；冷启动可用一份列表索引灌表。
- 标题到了就合并进表，不因滑动冻住。
- 清资讯缓存连坐删文章+Feed sidecar；确认短文案与倒计时不改；RSS 保留。
- 顶栏/卡内圆钮玻璃描边阴影与胶囊同源；圆钮阴影 `clip=true`；不另起采样源。

---
type: Implementation Pitfall
title: 分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住再消失
description: 分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住再消失
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-10-05T00:00:00Z
mem_id: mem-277
confidence: high
scene: triage-refresh-tip-one-source
sources: v14907-detail-optimizations
---

分流刷新提示的显示、列表动效 key、回顶和组定位下标必须读同一个值；禁止一边看执行中、一边看交接旗标，否则会先缩小停住再消失

# Related

- 汇总：[Project Memory](/memory/index.md)

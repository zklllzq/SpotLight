---
type: Implementation Pitfall
title: 交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .value；只靠闭包带过去的值宿主不会跟着变，冷
description: 交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .value；只靠闭包带过去的值宿主不会跟着变，冷启动回到顶部按钮就出不来
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-11-29T00:00:00Z
mem_id: mem-319
confidence: high
scene: floating-portal-read-state
sources: v15010-rss-open-source
---

交给浮动层宿主去画的内容，会变的值（显隐、回调）必须 rememberUpdatedState 后在内容里读 .value；只靠闭包带过去的值宿主不会跟着变，冷启动回到顶部按钮就出不来

# Related

- 汇总：[Project Memory](/memory/index.md)

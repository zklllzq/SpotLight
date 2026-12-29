---
type: Implementation Pitfall
title: `ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgress` 互相覆盖
description: `ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgress` 互相覆盖
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-26T00:00:00Z
mem_id: mem-169
confidence: high
scene: list-scroll-refcount
sources: v14720-island-livephoto-article-media
---

`ListScrollSession` 须 acquire/release 引用计数；禁布尔 `setInProgress` 互相覆盖

# Related

- 汇总：[Project Memory](/memory/index.md)

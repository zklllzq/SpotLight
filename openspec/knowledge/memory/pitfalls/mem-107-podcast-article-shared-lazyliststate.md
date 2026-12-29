---
type: Implementation Pitfall
title: 播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` remount 后须捕获 mount 前位置并
description: 播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` remount 后须捕获 mount 前位置并 `scrollToItem`；仅同 `rememberSaveable` ke
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-14T00:00:00Z
mem_id: mem-107
confidence: high
scene: podcast-article-shared-lazyliststate
sources: v14708-rotation-page-state-preserve; memory-okf-dedup; supersedes:mem-108
supersedes: mem-108
---

播客 Tab 文章横竖屏须共用**同一** `LazyListState`。`ArticleBlockList` remount 后须捕获 mount 前位置并 `scrollToItem`；仅同 `rememberSaveable` key 仍会双实例/视觉回顶

# Related

- 汇总：[Project Memory](/memory/index.md)

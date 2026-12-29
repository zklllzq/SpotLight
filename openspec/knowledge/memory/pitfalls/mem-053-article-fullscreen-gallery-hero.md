---
type: Implementation Pitfall
title: 全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；**禁止**用全屏层 `
description: 全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；**禁止**用全屏层 `graphicsLayer` scale/pivot 替代容器动画
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-04T00:00:00Z
mem_id: mem-053
confidence: high
scene: article-fullscreen-gallery-hero
sources: v14702-unified-glass-feed-notifications; phase7-supplement
---

全屏 hero 进/出须 **容器四角插值形变**（`computeHeroDisplayRect`+圆角 morph+遮罩淡入淡出）；**禁止**用全屏层 `graphicsLayer` scale/pivot 替代容器动画

# Related

- 汇总：[Project Memory](/memory/index.md)

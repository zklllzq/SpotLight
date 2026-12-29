---
type: Implementation Pitfall
title: 按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵控件。不得因此改小弹簧或缩放地板
description: 按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵控件。不得因此改小弹簧或缩放地板
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-12-03T00:00:00Z
mem_id: mem-285
confidence: high
scene: press-anim-layer-phase
sources: v14908-debug-only-podcast-edge-blur; v15012-article-body-fixes
---

按压缩放、形变、阴影、宿主透明度和栏目命中开关必须在图层、绘制或派生状态里读取。禁止在组合阶段读动画值，否则每帧重组整棵控件。不得因此改小弹簧或缩放地板

# Related

- 汇总：[Project Memory](/memory/index.md)

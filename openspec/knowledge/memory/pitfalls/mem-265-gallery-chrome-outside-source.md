---
type: Implementation Pitfall
title: 全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → prepareTree 栈溢出 SIGSEG
description: 全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → prepareTree 栈溢出 SIGSEGV。禁止在源子树里把 `LocalInsidePageBackdropSourc
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-17T00:00:00Z
mem_id: mem-265
confidence: high
scene: gallery-chrome-outside-source
sources: debug-gallery-self-sample-20260917; related:mem-194; related:mem-186; related:mem-095
---

全屏画廊 overlay 源只包图像；采样 chrome 必须是 layerBackdrop 兄弟。源内采自己 → prepareTree 栈溢出 SIGSEGV。禁止在源子树里把 `LocalInsidePageBackdropSource` 设成 false 冒充在源外。禁止为此拆玻璃 / tint-only / 关按压形变

# Related

- 汇总：[Project Memory](/memory/index.md)

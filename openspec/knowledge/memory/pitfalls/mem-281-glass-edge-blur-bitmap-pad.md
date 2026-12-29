---
type: Implementation Pitfall
title: Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透明材质垫页面底色。流动色要在同一次采样里
description: Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透明材质垫页面底色。流动色要在同一次采样里外扩，不能垫固定色圈
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-10-13T00:00:00Z
mem_id: mem-281
confidence: high
scene: glass-edge-blur-bitmap-pad
sources: v14908-debug-only-podcast-edge-blur
---

Kyant 外扩圈在位图内部是透明的，镜像填不到。只对不透明录制层、在效果位图里垫本栏底色。禁止屏上水平垫条，禁止给半透明材质垫页面底色。流动色要在同一次采样里外扩，不能垫固定色圈

# Related

- 汇总：[Project Memory](/memory/index.md)

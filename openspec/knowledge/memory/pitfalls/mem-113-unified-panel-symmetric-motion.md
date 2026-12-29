---
type: Implementation Pitfall
title: 掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + 
description: 掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + hide 前再覆写对称 motion
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-07-18T00:00:00Z
mem_id: mem-113
confidence: high
scene: unified-panel-symmetric-motion
sources: v14709-local-hdr-display-arch
---

掉帧优化后父级不每帧重组时，M3 ModalBottomSheet 子树会把 hideMotionSpec 盖回 FastEffects；须可见期周期覆写 + hide 前再覆写对称 motion

# Related

- 汇总：[Project Memory](/memory/index.md)

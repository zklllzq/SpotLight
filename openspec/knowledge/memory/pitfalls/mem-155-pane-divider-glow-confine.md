---
type: Implementation Pitfall
title: 分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCenterOverflow`。高亮走现有唯一
description: 分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCenterOverflow`。高亮走现有唯一 HDR 窗口光晕，由 shader `shapeMask` 裁进把手；禁止 `
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-155
confidence: high
scene: pane-divider-glow-confine
sources: v14719-unplanned-dep-bumps
---

分割线限位外只许 `visualWidthDp()` 橡胶；手指须 coerce 进手柄，禁 `allowGlowCenterOverflow`。高亮走现有唯一 HDR 窗口光晕，由 shader `shapeMask` 裁进把手；禁止 `confineGlowToHostShape=true`，禁止另加采样层或第二条 HDR 渲染

# Related

- 汇总：[Project Memory](/memory/index.md)

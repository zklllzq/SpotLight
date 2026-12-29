---
type: Implementation Pitfall
title: 光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgress=0` + `deferClockUn
description: 光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgress=0` + `deferClockUntilFirstGlow`。禁止 `-1` 维持按压扩张，禁 `awaiting
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-26T00:00:00Z
mem_id: mem-178
confidence: high
scene: show-press-finger-down-only
sources: v14720-island-livephoto-article-media; memory-okf-dedup; supersedes:mem-158
supersedes: mem-158
---

光晕 `showPress` 仅 `fingerDown`；松手 defer 须 `releaseAnimProgress=0` + `deferClockUntilFirstGlow`。禁止 `-1` 维持按压扩张，禁 `awaitingFirstGlowPresentation` 重开按压分支

# Related

- 汇总：[Project Memory](/memory/index.md)

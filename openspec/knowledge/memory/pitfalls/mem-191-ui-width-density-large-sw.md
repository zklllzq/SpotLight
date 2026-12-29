---
type: Implementation Pitfall
title: sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数（本版 A/B 中点≈0.938）
description: sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数（本版 A/B 中点≈0.938）
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-26T00:00:00Z
mem_id: mem-191
confidence: high
scene: ui-width-density-large-sw
sources: v14802-unified-list-scroll-arch
---

sw>600 若仍 `360/sw`+Min0.75 会钉在 0.75；字面改 `411/sw` 仍无效。大屏须冻结常数（本版 A/B 中点≈0.938）

# Related

- 汇总：[Project Memory](/memory/index.md)

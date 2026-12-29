---
type: Implementation Pitfall
title: `pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得要求 tran
description: `pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得要求 transport 仍在播。禁止关曲尾暂停来连播
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-02T00:00:00Z
mem_id: mem-229
confidence: high
scene: podcast-auto-continue-pause-at-end
sources: v14807-data-upgrade-podcast-experience
---

`pauseAtEndOfMediaItems` 曲尾后自动续播须认 `STATE_ENDED` / `END_OF_MEDIA_ITEM`，不得要求 transport 仍在播。禁止关曲尾暂停来连播

# Related

- 汇总：[Project Memory](/memory/index.md)

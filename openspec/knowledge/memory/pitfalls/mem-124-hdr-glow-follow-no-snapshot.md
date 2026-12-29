---
type: Implementation Pitfall
title: 已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 SurfaceView，否则跟手卡
description: 已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 SurfaceView，否则跟手卡
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-14T00:00:00Z
mem_id: mem-124
confidence: high
scene: hdr-glow-follow-no-snapshot
sources: v14713-liquid-fusion-edge-light
---

已存在 id 的 HDR 光晕点更新禁止写 Snapshot；须 `onPointsChanged` 直推 SurfaceView，否则跟手卡

# Related

- 汇总：[Project Memory](/memory/index.md)

---
type: Implementation Pitfall
title: 更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组
description: 更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-10-05T00:00:00Z
mem_id: mem-278
confidence: high
scene: heap-move-persist-first-screen
sources: v14907-detail-optimizations
---

更换分组必须同时写入冷启动首屏快照；只写 inbox 会在重启后被已落座快照盖回原组

# Related

- 汇总：[Project Memory](/memory/index.md)

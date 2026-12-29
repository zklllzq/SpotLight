---
type: Implementation Pitfall
title: 版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记
description: 版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-11-17T00:00:00Z
mem_id: mem-288
confidence: high
scene: migration-version-continuity
sources: v15001-design-refresh
---

版本号从 14807 起必须逐个连续。跳号只登记目标号会在启动时报缺少中间号并退出。中间无存储变化的号要补登记

# Related

- 汇总：[Project Memory](/memory/index.md)

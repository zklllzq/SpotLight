---
type: Implementation Pitfall
title: ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁止先 release 留空窗
description: ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁止先 release 留空窗
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-01T00:00:00Z
mem_id: mem-222
confidence: high
scene: prevec-screenoff-oplus-force-release-wakelock
sources: v14806-ai-search-semantic-priority
---

ColorOS 息屏约 20s 把预向量化 WakeLock 丢进 ForceRelease；续锁须先拿新锁再放旧锁，禁止先 release 留空窗

# Related

- 汇总：[Project Memory](/memory/index.md)

---
type: Implementation Pitfall
title: 自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合
description: 自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-15T00:00:00Z
mem_id: mem-255
confidence: high
scene: inbox-triage-incremental-pending
sources: v14902-ai-feed-topic-clusters
---

自动分流只送新增/未分流 pending 并 merge；手动重跑才全量 replaceAll。去重键必须是稳定链接集合

# Related

- 汇总：[Project Memory](/memory/index.md)

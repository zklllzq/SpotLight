---
type: Implementation Pitfall
title: 覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePolicy` 分叉，勿先改 OkHttp/
description: 覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePolicy` 分叉，勿先改 OkHttp/Coil 网络栈
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-154
confidence: high
scene: coil-prune-align-feed
sources: v14719-unplanned-dep-bumps
---

覆盖安装后封面转圈且 CDN DNS：先查 `CoilCacheCleaner` 与 `FeedCachePrunePolicy` 分叉，勿先改 OkHttp/Coil 网络栈

# Related

- 汇总：[Project Memory](/memory/index.md)

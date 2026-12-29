---
type: Implementation Pitfall
title: Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们做动态门控（pending 禁网、Ref
description: Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们做动态门控（pending 禁网、Referer 重试）时策略翻转不重发请求，已失败请求永久悬空；须 `key(...)
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-06T00:00:00Z
mem_id: mem-237
confidence: high
scene: coil-dynamic-network-gating
sources: v14810-system-fixes
---

Coil3 默认 model 相等委托不比 `networkCachePolicy`/`httpHeaders`：用它们做动态门控（pending 禁网、Referer 重试）时策略翻转不重发请求，已失败请求永久悬空；须 `key(...)` 重建 painter 或让 cacheKey/data 随策略变

# Related

- 汇总：[Project Memory](/memory/index.md)

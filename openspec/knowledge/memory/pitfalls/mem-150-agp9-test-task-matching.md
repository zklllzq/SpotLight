---
type: Implementation Pitfall
title: AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.matching`.configureEac
description: AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.matching`.configureEach
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-22T00:00:00Z
mem_id: mem-150
confidence: high
scene: agp9-test-task-matching
sources: v14719-unplanned-dep-bumps
---

AGP 9 下 `testReleaseUnitTest` 不能过早 `tasks.named`；用 `tasks.matching`.configureEach

# Related

- 汇总：[Project Memory](/memory/index.md)

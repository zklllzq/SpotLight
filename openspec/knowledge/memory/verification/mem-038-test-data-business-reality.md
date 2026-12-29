---
type: Verification Rule
title: 测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布当天收录、7 天未收藏清理），致 R10
description: 测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布当天收录、7 天未收藏清理），致 R10 异常修正误触发；改测试数据对齐「发布当天被 LightSpot 收录」的现实后
tags: [req-to-deliver, memory, verification]
timestamp: 2026-07-01T00:00:00Z
mem_id: mem-038
confidence: high
scene: test-data-business-reality
sources: ai-insight-batch-filter-fix
---

测试数据须符合业务现实：排序测试给 `firstSeenAt` 比 `pubDate` 晚 58 天，业务里不可能（发布当天收录、7 天未收藏清理），致 R10 异常修正误触发；改测试数据对齐「发布当天被 LightSpot 收录」的现实后才正确验证排序逻辑

# Related

- 汇总：[Project Memory](/memory/index.md)

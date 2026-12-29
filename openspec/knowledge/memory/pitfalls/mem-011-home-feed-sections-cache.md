---
type: Implementation Pitfall
title: 首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `computeSections`。文章页视频外
description: 首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `computeSections`。文章页视频外跳返回后，切回「全部来源」仍须恢复全量，不得复用污染缓存
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-06-28T00:00:00Z
mem_id: mem-011
confidence: high
scene: home-feed-sections-cache
sources: stabilize-ai-task-routing-and-inference; supersedes:mem-012
supersedes: mem-012
---

首页 `feedSectionsAndLabels` 异步缓存不得写入来源/日期/状态筛选结果；有筛选时须同步 `computeSections`。文章页视频外跳返回后，切回「全部来源」仍须恢复全量，不得复用污染缓存

# Related

- 汇总：[Project Memory](/memory/index.md)

---
type: Implementation Pitfall
title: Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list_titles.json` 灌表，单条 
description: Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list_titles.json` 灌表，单条 sidecar 仍是准绳，业务禁止 `getAll`
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-31T00:00:00Z
mem_id: mem-214
confidence: high
scene: dcs-feed-title-table-no-replace
sources: v14805-dcs-latin-word-digit-spacing
---

Feed 标题表须合并不得整表替换；禁止滑动冻结整表；冷启动禁止先扫译文分片再读已落盘标题。列表热路径可经 `_list_titles.json` 灌表，单条 sidecar 仍是准绳，业务禁止 `getAll`

# Related

- 汇总：[Project Memory](/memory/index.md)

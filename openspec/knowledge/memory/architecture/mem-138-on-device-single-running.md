---
type: Architecture Anchor
title: 端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向量、或预计算成为第三件。排队/暂停可并存
description: 端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向量、或预计算成为第三件。排队/暂停可并存
tags: [req-to-deliver, memory, architecture]
timestamp: 2026-09-01T00:00:00Z
mem_id: mem-138
confidence: high
scene: on-device-single-running
sources: v14806-ai-search-semantic-priority; v14716-npu-mainlite-cleanup-glow-feed-cache
---

端侧同时 running 仅允许 1 个主 LLM 生成 + 1 个用户主动 AI 搜索向量；禁止第二段生成、两路搜索向量、或预计算成为第三件。排队/暂停可并存

# Related

- 汇总：[Project Memory](/memory/index.md)

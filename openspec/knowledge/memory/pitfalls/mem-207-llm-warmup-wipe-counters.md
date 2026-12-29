---
type: Implementation Pitfall
title: warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_us`/`sample_us`；收藏空壳
description: warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_us`/`sample_us`；收藏空壳最多同会话再生成 1 次、不 unload、阶段为「生成中（重新生成）」
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-08-30T00:00:00Z
mem_id: mem-207
confidence: high
scene: llm-warmup-wipe-counters
sources: v14804-debug-disk-log-npu-dead-cleanup
---

warmup/reset 须同一套 wipe+清零 `prompt_len`/`prefill_us`/`decode_us`/`sample_us`；收藏空壳最多同会话再生成 1 次、不 unload、阶段为「生成中（重新生成）」

# Related

- 汇总：[Project Memory](/memory/index.md)

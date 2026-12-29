---
type: Verification Rule
title: Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户点测哪包就分析哪包；禁止测 Releas
description: Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户点测哪包就分析哪包；禁止测 Release 却拉 debug。卡顿先抓 perfetto，分主线程、渲染线程和 GPU。
tags: [req-to-deliver, memory, verification]
timestamp: 2026-10-13T00:00:00Z
mem_id: mem-192
confidence: high
scene: coloros-logcat-livephoto-wash
sources: v14802-unified-list-scroll-arch; v14805-dcs-latin-word-digit-spacing; v14904-feed-card-soft-motion; v14908-debug-only-podcast-edge-blur; v14903-architecture-overhaul; supersedes:mem-256
supersedes: mem-256
---

Debug 问题先读包内 `files/debug_session_logs` 整份会话仓，禁止只靠 logcat。用户点测哪包就分析哪包；禁止测 Release 却拉 debug。卡顿先抓 perfetto，分主线程、渲染线程和 GPU。复测前实时采集须 `-b all`，禁 `--uid`/`--pid`/`-T`。分析升级禁止装机后先 `logcat -c`，须整份 `-d -b all` 落盘后再本地裁

# Related

- 汇总：[Project Memory](/memory/index.md)

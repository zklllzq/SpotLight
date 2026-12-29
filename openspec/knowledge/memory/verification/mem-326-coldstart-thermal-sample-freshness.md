---
type: Verification Rule
title: 冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal headroom` 常恒为 0、不可单独当
description: 冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal headroom` 常恒为 0、不可单独当「不闲」；`dumpsys cpuinfo` 可能是过期窗口。须用实时 top/
tags: [req-to-deliver, memory, verification]
timestamp: 2026-12-01T00:00:00Z
mem_id: mem-326
confidence: high
scene: coldstart-thermal-sample-freshness
sources: v15011-bugfix-batch; v15010-rss-open-source; supersedes:mem-322
supersedes: mem-322
---

冷启动对比变慢须先排除设备热限频（含 cpufreq scaling_max）。ColorOS 上 `thermal headroom` 常恒为 0、不可单独当「不闲」；`dumpsys cpuinfo` 可能是过期窗口。须用实时 top/温度，并先排热与尖刺再归因代码或基线；未分清热限频不得猛改产品代码

# Related

- 汇总：[Project Memory](/memory/index.md)

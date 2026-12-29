---
type: Implementation Pitfall
title: 统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面板里的高度过渡直接到最终值；禁止改玻璃、
description: 统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面板里的高度过渡直接到最终值；禁止改玻璃、把手或边距来躲。被日志否定的猜测不要留在代码里
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-10-15T00:00:00Z
mem_id: mem-286
confidence: high
scene: unified-panel-open-content-size
sources: existing-feature-optimizations
---

统一面板拉起末尾再长一截时，先分清是内容在长还是面板落点在变。内容侧常见是卡片内容形变从起点被拿去当高度。拉起完成前让面板里的高度过渡直接到最终值；禁止改玻璃、把手或边距来躲。被日志否定的猜测不要留在代码里

# Related

- 汇总：[Project Memory](/memory/index.md)

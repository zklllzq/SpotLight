---
type: Delivery Constraint
title: 禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除，禁止加回。此类降视觉反复被否，须架构修
description: 禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除，禁止加回。此类降视觉反复被否，须架构修 + 回归单测。OpenCL 不常驻是产品决策，收窄驻留也不得借此降视觉
tags: [req-to-deliver, memory, constraints]
timestamp: 2026-08-29T00:00:00Z
mem_id: mem-076
confidence: high
scene: anr-no-degrade-visual
sources: v14706-backdrop-liquid-glass-c; v14710-foreground-power-thermal; v14717-cpu-residency-npu-dead-cleanup; memory-okf-dedup; supersedes:mem-087; supersedes:mem-141
supersedes: [mem-087, mem-141]
---

禁止为 ANR/卡顿拆 Backdrop、拆 Tag 按压形变/回弹、或按压期 tint-only；Haze 已产品移除，禁止加回。此类降视觉反复被否，须架构修 + 回归单测。OpenCL 不常驻是产品决策，收窄驻留也不得借此降视觉

# Related

- 汇总：[Project Memory](/memory/index.md)

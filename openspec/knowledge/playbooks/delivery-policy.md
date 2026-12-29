---
type: Playbook
title: req-to-deliver Delivery Policy
description: 版本号、文档刷新、tasks 模板与 surface 交付策略摘要。
tags: [req-to-deliver, playbook, delivery]
timestamp: 2026-12-26T17:26:03Z
---

# Scope

- **版本号**：仅用户消息明示 `versionName`/`versionCode` 时可 bump；否则禁止改 version 字段。
- **文档**：每次 change 必刷新 README + UPGRADE（有 bump 开新版本块；无 bump 并入当前版本段）。
- **tasks**：独立 Task「版本号更新」「README 与 UPGRADE 刷新」；实现 task 含 RED→GREEN→BUILD→QA。
- **surface**：web / ios-native / android-native / macos-native / cross-platform / no-ui 分流 QA 与视觉预览。

# Citations

[1] req-to-deliver skill `reference/delivery-policy.md`（完整策略，OpenSpec 流程内 Phase 3 前 Read）

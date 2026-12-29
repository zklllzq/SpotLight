---
type: Implementation Pitfall
title: 有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog.confirm`。禁止用清理数据的确认
description: 有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog.confirm`。禁止用清理数据的确认删除当通用弹窗夹具
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-10T00:00:00Z
mem_id: mem-247
confidence: high
scene: cli-dialog-blocks-open
sources: v14901-app-cli
---

有产品弹窗挡住要点的卡片时开文必须失败并写明先关弹窗；关取消走 `dialog.dismiss`、确认走 `dialog.confirm`。禁止用清理数据的确认删除当通用弹窗夹具

# Related

- 汇总：[Project Memory](/memory/index.md)

---
type: Session Memory Digest
title: Session — v14905-ai-triage-merge-ignore
description: Phase artifact (session-memory-digest.md) for change v14905-ai-triage-merge-ignore.
tags: [req-to-deliver, memory, phase-7, v14905-ai-triage-merge-ignore]
timestamp: 2026-09-23T05:48:29Z
change: v14905-ai-triage-merge-ignore
---
# Session Memory Digest

## 整段会话做了什么

立项到收尾都在 `req/v14905-ai-triage-merge-ignore`。产品面是：透明 PNG 按不透明内容量盒、面板糊从 0 收到 0、组标题可换行并带第二枚按钮、合并/忽略落盘且可导入导出、Debug 注入不落盘、冷启动读已写好的完整分组、1 秒窗只挡整表替换。实现阶段又加上筛选只在进程内生效且不改快照组序。用户接受冷启动可以慢于 350ms。规格已按这个口径改过再归档。

## 踩坑与回退

筛选一度把筛过的组序写进冷启动快照，又一度让运行中筛选失效。最终：快照只存未筛选组序；有筛选时屏幕用切片。为抠冷启动把离屏播客/设置整棵卸出树，耗时没进 350ms，第一次切页变卡，用户要求只回退这一笔，已加回。ViewModel 分文件直读总容器、组标题裸 Text、行为对象用 Rules 后缀，已改成注入、展示文案组件、Policy。

## 真机与单测债务

桌面冷启动稳定约 366–377ms，用户说可以不达标。调试和发布构建错误与警告都是 0。用户确认未测清单已经测过，并点了真机没问题。manual-qa 里多行没有逐条新证据，状态写成用户确认已测。

## 建议写入 memory 的候选

- [实现陷阱] 冷启动抠耗时不得把离屏 TAB 整棵卸出树。 | scene: cold-start-tab-layer | confidence: high
- [实现陷阱] 来源/日期/状态筛选不得改已存组序；本次进程里筛选仍要生效，冷启动恢复默认。 | scene: home-filter-vs-snapshot | confidence: high

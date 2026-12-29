---
type: Implementation Pitfall
title: 每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值相等的 `ModifierNodeEle
description: 每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值相等的 `ModifierNodeElement` 数据类。逐字拼接字符串是平方级，长段落须只记起止、每段截一次
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-12-15T00:00:00Z
mem_id: mem-329
confidence: high
scene: modifier-lambda-never-skips
sources: v15101-article-body-perf
---

每次组合新建 `onPlaced {}` 等 lambda 的修饰符永远不相等，子级无法跳过重组。正文逐块修饰符须写成值相等的 `ModifierNodeElement` 数据类。逐字拼接字符串是平方级，长段落须只记起止、每段截一次

# Related

- 汇总：[Project Memory](/memory/index.md)

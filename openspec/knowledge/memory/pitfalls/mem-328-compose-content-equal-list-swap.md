---
type: Implementation Pitfall
title: 内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深比。会话正文与页面已读出的正文内容相同时
description: 内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深比。会话正文与页面已读出的正文内容相同时必须沿用同一个对象，看图与译文对齐也取这一份
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-12-15T00:00:00Z
mem_id: mem-328
confidence: high
scene: compose-content-equal-list-swap
sources: v15101-article-body-perf
---

内容相等的新列表换进组合参数时，Compose 槽位按 equals 判同、不换存的对象，之后每次重组都对旧对象逐元素深比。会话正文与页面已读出的正文内容相同时必须沿用同一个对象，看图与译文对齐也取这一份

# Related

- 汇总：[Project Memory](/memory/index.md)

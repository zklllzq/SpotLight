---
type: Implementation Pitfall
title: RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateF
description: RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateFormat`/`DateTimeFormatter` 半截回退；同 link 刷
tags: [req-to-deliver, memory, pitfalls]
timestamp: 2026-09-05T00:00:00Z
mem_id: mem-235
confidence: high
scene: feed-pubdate-retention
sources: v14809-home-subscription-settings-vm
---

RSS `pubDate` 展示解析须拆词+GMT `Calendar`（`parsePubDateForLabel`），禁止 ICU/`SimpleDateFormat`/`DateTimeFormatter` 半截回退；同 link 刷新仅内容变才跟 RSS 时间（`FeedPubDateRetentionPolicy`）；禁止单源硬编码修时

# Related

- 汇总：[Project Memory](/memory/index.md)

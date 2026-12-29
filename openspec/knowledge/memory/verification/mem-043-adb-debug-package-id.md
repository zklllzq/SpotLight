---
type: Verification Rule
title: installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）。声称安装成功或已修好须同时给出 adb
description: installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）。声称安装成功或已修好须同时给出 adb install 输出 + 该包 lastUpdateTime/versionN
tags: [req-to-deliver, memory, verification]
timestamp: 2026-08-29T00:00:00Z
mem_id: mem-043
confidence: high
scene: adb-debug-package-id
sources: v14702-unified-glass-feed-notifications; post-phase5-incidents; memory-okf-dedup; supersedes:mem-048; supersedes:mem-052
supersedes: [mem-048, mem-052]
---

installDebug 验证包名 `com.xmankevin.lightspot.debug`（非 release）。声称安装成功或已修好须同时给出 adb install 输出 + 该包 lastUpdateTime/versionName + 用户复现步骤结果。禁止只查错包名或空口

# Related

- 汇总：[Project Memory](/memory/index.md)

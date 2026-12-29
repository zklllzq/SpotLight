---
type: Verification Rule
title: 版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的机器上再测，都会造出变慢假象。降级安装会
description: 版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的机器上再测，都会造出变慢假象。降级安装会触发迁移拒绝
tags: [req-to-deliver, memory, verification]
timestamp: 2026-10-05T00:00:00Z
mem_id: mem-241
confidence: high
scene: version-compare-same-code-form
sources: v14810-system-fixes; v14907-detail-optimizations
---

版本对照（如冷启动）必须同一天、同一台机器、同 versionCode、同构建形态交替测；拿另一天的数字或在已是新版本的机器上再测，都会造出变慢假象。降级安装会触发迁移拒绝

# Related

- 汇总：[Project Memory](/memory/index.md)

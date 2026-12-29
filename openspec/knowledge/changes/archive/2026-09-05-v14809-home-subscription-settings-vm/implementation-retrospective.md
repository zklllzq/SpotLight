---
type: Implementation Retrospective
title: Implementation — v14809-home-subscription-settings-vm
description: Phase artifact (implementation-retrospective.md) for change v14809-home-subscription-settings-vm.
tags: [req-to-deliver, implementation, phase-5, v14809-home-subscription-settings-vm]
timestamp: 2026-09-05T14:58:22Z
change: v14809-home-subscription-settings-vm
---
# Implementation Retrospective

## Bug 修复链

- 无 QA 缺陷修复（本波一次通过编译与 45 项守卫/回归测）。

## 组件回归风险

- 无「改 A 坏 B」回归（守卫测 + 既有 InboxTriage/ReadLater/HomeAiInsight/SettingsCardRow 回归测全绿）。

## 反复修改与试错

- `HomeScreenComponents.kt:422`「Condition is always true」：先后尝试加 `coverLoadFailed` / `coverUi.coverLoadFailed` 均仍报恒真，最终 `@Suppress("USELESS_CAST", "SENSELESS_COMPARISON")`；勿再犯：Compose 快照态判空编译器误报恒真时，直接 suppress，不要为消警告加冗余条件。
- `UnifiedPanel.kt:220` `INVISIBLE_REFERENCE`：曾误加 `"UNSUPPORTED"` / `"UNSPECIFIED_COMPARISON"` 抑制名引入第二条告警，最终回退为原有 `INVISIBLE_MEMBER + INVISIBLE_REFERENCE`（基线既有，保留）；勿再犯：不要为压一条告警乱加抑制名。

## 最终行为

- 首页只订 VM 切片；速览 per-link；稍后读整表下沉；分流候选 VM 单源；设置子页全部经 VM；删死页 DeepSeekSettingsScreen；版本 1.4.8.09 / 14809；迁移 noStorageChanges；README/UPGRADE 刷新；debug+release 编译 error 0、warning 1（基线既有 UnifiedPanel 抑制）。

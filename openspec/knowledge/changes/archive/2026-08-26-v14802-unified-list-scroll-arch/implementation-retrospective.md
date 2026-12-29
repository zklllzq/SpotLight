---
type: Implementation Retrospective
title: Implementation — v14802-unified-list-scroll-arch
description: Phase artifact (implementation-retrospective.md) for change v14802-unified-list-scroll-arch.
tags: [req-to-deliver, implementation, phase-5, v14802-unified-list-scroll-arch]
timestamp: 2026-08-26T08:31:12Z
change: v14802-unified-list-scroll-arch
---
# Implementation Retrospective

## Bug 修复链

- **Diag 采不到**：事后 `logcat -d` 时 ColorOS main 被 LivePhoto hex 冲掉 → 升 `listScroll`/`columnScroll` 为 Log.i + 复测前实时 `tee` → 502 条 Diag 实证。
- **大屏控件过小**：原 1B 钉 Min=0.75 体感偏小 → 试 A(0.876)/B(1.0)/中点(0.938) → STOP_5 用户锁定中点并 `density-fold-into-change`。

## 组件回归风险

- `ProvideUnifiedListScroll` ↔ 资讯/播客薄封装 ↔ Settings Lazy/非 Lazy：改入口须保持 BackToTop Lite 与卡池门控；禁列表路径 `setUiPerformanceProtected`。
- `UiWidthDensityScale`：仅 sw>600 冻结；窄/中屏仍 360/sw；Overlay/Dialog 仍靠 `ProvideUiWidthDensity` 重注入。
- Tab 壳删 `toolbarVisibleState`：须保留 `portraitBottomTabScrollVisible`（mem-067 底栏 haze 勿误改）。

## 反复修改与试错

- WIP 初锁 list-only / 排除密度 → 真机后改密度并 STOP_5 正式纳入；勿再静默把越界脏文件打进 list PR。
- 密度公式：字面 `411/sw` 在 Min=0.75 下对 sw>600 无效 → 改为冻结常数（中点）。

## 最终行为

- 统一列表滚动入口 + 设置补齐 + toolbar 死写读删除 + Diag。
- sw>600：`scale = (360/411 + 1)/2 ≈ 0.938`。
- manual-qa：已测路径通过；**横屏未测缺口**（mem-187）。

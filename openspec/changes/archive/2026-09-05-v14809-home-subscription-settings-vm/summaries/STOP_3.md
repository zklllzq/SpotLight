# STOP_3 — 立项（全文）

- change：v14809-home-subscription-settings-vm
- 时间：2026-09-05
- 分支：feat/v14809-home-subscription-settings-vm（本技能创建）

## Proposal 要点

把首页「整页重算」改成「谁变谁重绘」，设置子页从「页面直接翻仓库」改成「页面只问本页管家」，删一个没人进的旧设置页，版本升到 1.4.8.09。

## Specs / Tasks 条数

- specs：5 个 delta（新建 home-feed-subscription-scoping、settings-viewmodel-boundary；改 app-architecture-snapshot、config-import-export、version-aware-data-migration）
- tasks：12 组

## 规格检查

- `openspec validate --strict`：通过

## 是否只改内部不改对外行为

- 否（behavior-change；写 specs）。本波不改存储格式（14809 noStorageChanges）。

## surface / platforms

- android-native（安卓手机）

## 视觉预览

- 不出图（无新布局，复用现有壳；仅订阅与设置 VM 重构）

## 版本变更表

| 字段 | 原值 | 新值 |
|---|---|---|
| versionName | 1.4.8.08 | 1.4.8.09 |
| versionCode | 14808 | 14809 |

## change 路径

- `openspec/changes/v14809-home-subscription-settings-vm/`

## STOP_2 遗留处置

5 条「写方案前必须先改」已全部在 design.md 处置（VM 作用域、导入导出存活、速览去重、分流时序、豁免清单）。

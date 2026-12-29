---
type: Implementation Retrospective
title: Implementation — v14901-app-cli
description: Phase artifact (implementation-retrospective.md) for change v14901-app-cli.
tags: [req-to-deliver, implementation, phase-5, v14901-app-cli]
timestamp: 2026-09-10T03:47:17Z
change: v14901-app-cli
---
# Implementation Retrospective

## Bug 修复链

- 真机看不见 TAB 按压/滑到更多设置/开关拇指：回包 SUCCESS 但跳过已在目标态的手势，且每条命令先起 CliWarmActivity 把首页暂停，动画在不可见窗口播完。改为始终点 TAB/设置行；已在前台不再起透明页；横屏优先点 Rail 命中层。
- 开关拨两次：已在目标态时先拨反再拨回。改为只朝 `--enabled` 拨一次。

## 组件回归风险

## 反复修改与试错

- 组件/路径：`cli/CliSettingsArrive` · 现象：分步写状态后页面进出看得见、开关按压没有 · 根因：同一条命令仍改 DataStore，没打到开关拇指 · 最终解法：命中登记 + Activity DOWN/UP，开关走已有 DampedDrag 按压 · 勿再犯：禁止同一帧写完底栏+子页+开关终态


## 最终行为

- 调试包经 `scripts/lsctl` 发令；正式包无套接字。手势打真实命中，禁止只写页码/子页/滚动目标。
- 横屏与竖屏同一命令编号；横屏打侧栏。观察分左栏/右栏/leftover；首页 TAB 时右栏可仍是设置子页。
- 有弹窗挡卡片时开文失败；先 `dialog.dismiss`。连发用 `serial --run` 本机逐步跑，目录无 `journey.*`。套餐链接用 `$HIT_ARTICLE`。
- 总结 HTML 每次都写，分段与表头大白话，跟技能同一套说法。

---
type: Implementation Retrospective
title: Implementation — v15009-detail-optimizations
description: Phase artifact (implementation-retrospective.md) for change v15009-detail-optimizations.
tags: [req-to-deliver, implementation, phase-5, v15009-detail-optimizations]
timestamp: 2026-11-26T01:12:35Z
change: v15009-detail-optimizations
---
# Implementation Retrospective

## Bug 修复链

- 下拉刷新胶囊停在「下拉刷新」。尝试 1：收起被取消时用不可取消块把状态清掉，位移和「正在按住」会拆开。尝试 2：清状态改到收尾；回弹走完才清位移和「正在按住」，被新一轮刷新打断时只清旧结果文案和透明度。两轮。勿再犯：回弹没走完不要先清掉「正在按住」。
- 刷新基线的进页脚本停在 `nav.settings.back`，报缺少内容。不是进页走完了。横屏左栏已是资讯，右栏清理数据还在，返回钮因为「这个栏目当前没选中」被从可点名单删掉。最终：还落在窗口里的控件继续登记，只有滑出窗口的保活层才删。脚本重跑通过。勿再犯：没选中不等于看不见。

## 组件回归风险

- 调试包命中登记（`cliHit` / 读屏节点）：离屏保活层如果布局框仍落在窗口里，会重新登记。不要改回「没选中就删」。

## 反复修改与试错

- 图标表先按例外名留下，用户要求改成允许的后缀，已改成 `AppIconStore`，例外行已删。
- 搜索圆钮的命令编号曾用同名变量绕过检查，已改成普通函数。

## 最终行为

- 超长图不把模糊缓存当最终图；刷新切栏目会收起；驻留不挡超时自动刷新；图标走统一表；调试包读屏再点；首页默认大标题加搜索圆钮；冷启动后上滑回顶仍按原阈值出现。

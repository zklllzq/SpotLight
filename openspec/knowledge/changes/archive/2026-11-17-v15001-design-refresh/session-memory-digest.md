---
type: Session Memory Digest
title: Session — v15001-design-refresh
description: Phase artifact (session-memory-digest.md) for change v15001-design-refresh.
tags: [req-to-deliver, memory, phase-7, v15001-design-refresh]
timestamp: 2026-11-17T15:25:11Z
change: v15001-design-refresh
---
# Session Memory Digest

## 整段会话做了什么

这次要做的是统一控件外观焕新，版本定到 1.5.0.01（15001），分支 `req/v15001-design-refresh`。范围收成九项：按钮状态过渡、筛选文字交换、分段控件、标签、勾选、输入框、菜单、面板、提示。用户删掉了「四项不齐不能升版本号」这条活记忆。实现落在统一组件上：按钮可显示进行中和调用方结果，筛选整段换字，分段控件高 40 内边距 4，勾选 24 对勾弹性出现，输入框聚焦加主题色边，菜单打开改弹簧且项错开，提示弹性出现。真机看过之后，标签选中描边撤掉，面板从触发点长开也撤掉，改回底部升起 380 毫秒，平板最宽 440。退出搜索时列表顶距改成只跟顶栏实测高度。覆盖安装曾因迁移号不连续起不来，已把 14915 到 15000 补成无存储变化。冷启动 10 次首页就绪均值 211.8 毫秒。用户确认阶段过关后归档。

## 踩坑与回退

- 版本从 14914 跳到 15001 时只登记了目标号，启动报缺少 14915。根因是迁移清单从 14807 起必须逐号连续。
- 面板先改缩放原点，再改成窗口矩形，玻璃跟着变形。用户要求恢复 main 的拉起。最终只保留底部升起，不缩放玻璃。
- 退出搜索时列表用了「筛选行完全展开」的估算高度，摘要卡和分页符先跳到位。改为只用实测顶栏高度。
- 胶囊文字交换的两个分支曾经写成一样，等于标记无效。已改成筛选、进行中、结果整段交换，其它文案小幅交换。
- 菜单项错开只在第一次打开时播放。已改成每次打开重新错开。

## 真机与单测债务

- 真机：PMA120，release 1.5.0.01，安装带 baseline profile。用户看过焦点色、标签、按钮、面板，并确认阶段过关。
- 冷启动：`release-coldstart-20261117-2318.txt`，10 次全冷启动，首页就绪均值 211.8 毫秒，中位数 208.5 毫秒。
- 分段控件没有页面调用，只提供了组件。
- 平板面板只限制最宽 440，没有改成靠着光轨。
- 相关单测：面板位移规格、设计登记、搜索顶距、视觉锁值，发布编译通过。

## 建议写入 memory 的候选

- 跳版本号时迁移清单必须把中间每个号补上，否则启动直接退出。归类：实现陷阱。scene: migration-version-continuity。confidence: high
- 面板不要用缩放玻璃来假装从触发点长开；真机否定后保持底部升起。归类：实现陷阱。scene: panel-trigger-scale-rejected。confidence: high
- 退出搜索的列表顶距只用顶栏实测高度，不用展开后的估算值抢跑。归类：实现陷阱。scene: home-search-exit-motion。confidence: high
- 四项不齐不得升版本号已从活记忆删除，不得写回去。归类：边界与禁区。scene: four-pillar-version-gate-removed。confidence: high

---
type: Implementation Retrospective
title: Implementation — v14905-ai-triage-merge-ignore
description: Phase artifact (implementation-retrospective.md) for change v14905-ai-triage-merge-ignore.
tags: [req-to-deliver, implementation, phase-5, v14905-ai-triage-merge-ignore]
timestamp: 2026-09-23T05:48:29Z
change: v14905-ai-triage-merge-ignore
---
# Implementation Retrospective

## Bug 修复链

- 冷启动快照被筛选改写：筛选写入可见组序 → 用户指出快照仍是筛选后的组序 → 筛选不再落盘、不再重排；屏幕上的筛选仍切片。再出现「运行期间筛选不生效」是因为冻结把筛过的组丢掉 → 有筛选时可见列表用切片，无筛选时用未筛选原序。勿再犯：筛选与快照组序分成两条路。
- 冷启动耗时：空着的播客/设置层整棵不进树，三次稳定仍在 370ms 上下，且冷启动后第一次切 TAB 变卡 → 用户要求只回退这一笔。已撤回空层不进树、底栏少一层合成、分组重算后移。勿再犯：不要靠卸掉已访问页的滑层来抠冷启动。
- 架构核对：`PodcastViewModel` / `HomeViewModelInitFeed` 直读 `AppContainer.startupGate`；组标题裸 `Text`；`InboxTriageHeapUserRules` 行为对象后缀不对。已改为注入 `awaitStartupReady`、`DisplayAnnotatedText`、`InboxTriageHeapUserPolicy`。文章绑定的性能保护窗改为注入 `setUiPerformanceProtected`（仍走总容器上「写保护窗并重算资源压力」那一个函数）。

## 组件回归风险

- 离屏 TAB 层 · 冷启动为了少一层全屏合成而整棵不进树 · 第一次切播客/设置要现挂整页，主线程连着 relayout · scene: cold-start-tab-layer · 安全改法：层留在树上，只在内容未访问时不组合内容。
- 首页筛选 · 为了不把筛选写进快照而关掉重排 · 运行中筛选一度完全不生效 · scene: home-filter-vs-snapshot · 安全改法：快照只写未筛选组序；屏幕可见列表在有筛选时用切片。

## 反复修改与试错

- 冷启动「为什么读到另一套组序」来回用了普通列表模式、筛选落盘、空调用分支等解释。勿再犯：冷启动只读已经写好的快照；组序在用户操作当时写盘，不在冷启动时重算。
- 同一会话里先拆离屏层、再按用户要求加回。勿再犯：耗时优化不得卸已挂载栏目。

## 最终行为

- 合并/忽略规则进 inbox triage 店，可导入导出；14905 迁移不改写已有分流快照。
- 筛选只在本次进程生效，冷启动恢复默认，且不改已存组序。
- 冷启动读已落盘的列表模式和完整分组。真机稳定约 366–377ms。2026-09-23 用户接受不达标；1 秒窗和关联任务不额外延后仍然有效。
- 组标题、篇数、跳转箭头走展示文案组件，左对齐。
- 面板暗罩按展开比例线性变化。

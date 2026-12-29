---
type: Implementation Retrospective
title: Implementation — v14907-detail-optimizations
description: Phase artifact (implementation-retrospective.md) for change v14907-detail-optimizations.
tags: [req-to-deliver, implementation, phase-5, v14907-detail-optimizations]
timestamp: 2026-10-05T08:01:30Z
change: v14907-detail-optimizations
---
# Implementation Retrospective

## Bug 修复链

- 更换分组弹窗闪现且卡顿。尝试 1：只显示几条可见分组（用户拒绝）。最终：删掉弹窗，右滑后打开已有议题目录，目标卡右侧「更换到这里」。根因：弹窗里一次组合几十个玻璃按钮。勿再犯：不要为换组再做第二套选择界面。
- 更换结果重启后回到原组。尝试 1：只写 inbox DataStore。最终：同一笔里再写冷启动首屏快照。根因：冷启动优先用已落座的首屏快照，不读刚写的 DataStore 组。勿再犯：改组后的结果必须进首屏快照。
- 切 AI 分流 / 普通列表后，已关注组被抬到前面。最终：这次切换 `allowReorder = false`。根因：切换时重跑了组排序，关注组在同一时间带里被提前。勿再犯：模式切换不重排资讯页组序。
- 冷启动被判比 1.4.9.06 慢。尝试 1：在已经是 1.4.9.07 的手机上再测 10 次（用户指出这不是旧版）。最终：独立工作区编出 1.4.9.06，versionCode 仍用 14907，同一天交替各 20 次，中位数 250.5ms 对 244ms，没有变慢。根因：拿 10 月 3 日的 231ms 和 10 月 5 日比。勿再犯：对照必须同一天、同一台机器、同一 versionCode。

- 分流刷新提示消失前先缩小、停住、再消失。根因：列表显示提示条看 triageExecuting / anotherTaskAhead，动效 key、回顶和组定位下标还看 running；收尾交接先清 running，再写快照和标签，这段时间动效把还在的提示条当成离开（缩到 0.94 停住），finally 清标志后才淡出。最终：InboxTriageUiState.refreshTip 作为唯一来源，四处都读它；守卫禁止 showRefreshTip 再看 running。勿再犯：同一个列表项的显隐，列表、动效 key、下标计算必须读同一个值。

## 组件回归风险

- `UnifiedAnimateUnclippedContentHeight`：先去掉高度过渡，面板壳和内容脱节；加回并按动画高度裁切。scene: panel-height-follow
- 面板渐隐：叠第二层玻璃和底板对不上；改为把内容边缘透掉，露出已有底板。scene: overlay-fade-plate
- 摘要区高度信号：首次组合就发「在动」，首页白重组。改为只有滑动或展开才发。scene: summary-height-signal
- 右滑配置每次新建，分流卡没法跳过重组。改为按卡片记住。scene: swipe-move-config

## 反复修改与试错

- 更换分组不要做自定义弹窗，也不要只列出几条。打开议题目录。
- 资讯页组序保持原来的时间带。只改目录里的分段排序，和组内现在读 / 稍后读 / 可跳过。
- 筛选标签是分段名称（全部、已关注、其他议题等），不是每一组的标题。
- 冷启动数字不要拿另一天的测量当基线。

## 最终行为

- 分流排队：前面真有任务才显示「将在其他任务完成后刷新分流」；分流自己在跑才显示「正在刷新分流」。
- 议题目录：异常组在最上；已关注、其他各自按首字母。筛选第一颗是「全部」。
- 右滑「更换分组」打开议题目录；「更换到这里」后重启仍在新组；异常组和原组不能当目标。切列表模式不重排组。
- 组内：现在读、稍后读、可跳过，同档新的在前。
- 有画像摘要时不再另挂实时关注、不感兴趣和向量贴近度。阅读深度每分钟 500 字，升级和导入配置时重算。
- 亮色按压光 `#4080FF`。播客非高亮行轻微模糊。摘要高度变化时分页点和列表一起动。
- Backdrop 2.0.1。版本 1.4.9.07 / 14907。

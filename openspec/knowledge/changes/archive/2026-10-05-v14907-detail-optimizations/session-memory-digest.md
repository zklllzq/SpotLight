---
type: Session Memory Digest
title: Session — v14907-detail-optimizations
description: Phase artifact (session-memory-digest.md) for change v14907-detail-optimizations.
tags: [req-to-deliver, memory, phase-7, v14907-detail-optimizations]
timestamp: 2026-10-05T08:01:30Z
change: v14907-detail-optimizations
---
# Session Memory Digest

## 整段会话做了什么

1.4.9.07 细节优化，分支 `req/v14907-detail-optimizations`。用户拍板后实现：分流排队文案、议题目录分段首字母和筛选标签、右滑更换分组、组内现在读/稍后读/可跳过、有画像时不再挂实时附加数据、阅读深度 500 字在升级和导入时重算、播客收起时长和非高亮模糊、摘要高度带动列表、亮色按压光浅蓝、Backdrop 2.0.1、版本 1.4.9.07。

真机反复改：更换分组从自定义弹窗改成打开议题目录并带「更换到这里」；结果要写入冷启动首屏快照；切列表模式不重排组；面板高度跟随并裁切；标签光晕跟随；渐隐透出底板；目录能滑到底；提示条消失不再先缩小停住。

冷启动：先误用另一天的 231ms，又在已经是 1.4.9.07 的手机上重测。之后独立工作区编出 1.4.9.06（versionCode 仍 14907）同一天交替各 20 次，中位数 250.5ms 对 244ms，没有变慢。

用户确认在真机上看过、没有问题。环境警告 CXX5304 选择带着过。规格已写回并归档。

## 踩坑与回退

- 更换分组不要做弹窗，也不要只列几条。
- 只写 inbox 不够，冷启动用已落座首屏快照。
- 模式切换里 `allowReorder = true` 会把已关注组抬到时间带前面。
- 提示条显示看执行中、动效 key 看 running，收尾会先缩小停住。
- 冷启动对照必须同一天、同一台、同 versionCode。

## 真机与单测债务

- 正式包 1.4.9.07，`lastUpdateTime=2026-10-05 15:55:34`，`speed-profile` / `install-dm`。调试包 15:51:41。
- 约束相关测试 1679 条，0 失败。
- CXX5304（SDK 目录 android-37）用户接受带着过，未改本机、未改构建配置。
- 无未关缺陷。

## 建议写入 memory 的候选

- [实现陷阱] 分流刷新提示的显示、动效 key、回顶和组定位必须读同一个值 | scene: triage-refresh-tip-one-source | confidence: high
- [实现陷阱] 更换分组必须写入冷启动首屏快照 | scene: heap-move-persist-first-screen | confidence: high
- [边界与禁区] 切换 AI / 普通列表不得重排主题组 | scene: list-mode-switch-no-heap-reorder | confidence: high
- [测试与验证] 冷启动对照必须同一天同一台同 versionCode 交替测 | scene: version-compare-same-code-form | confidence: high

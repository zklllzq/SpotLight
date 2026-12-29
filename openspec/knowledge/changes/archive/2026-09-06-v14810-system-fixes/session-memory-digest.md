---
type: Session Memory Digest
title: Session — v14810-system-fixes
description: Phase artifact (session-memory-digest.md) for change v14810-system-fixes.
tags: [req-to-deliver, memory, phase-7, v14810-system-fixes]
timestamp: 2026-09-06T01:26:35Z
change: v14810-system-fixes
---
# Session Memory Digest

## 整段会话做了什么

1.4.8.10 系统性修复与优化（8 bug + 9 优化 + 2 架构），全流程 Explore → Critic → Propose → Audit → Apply(TDD) → QA → Closeout。关键决策：架构全包（all-in-this-change）、NI 全空走正文默认整理、菜单点外部收起、窄面板底角保持直角、流体云先试 OEM 直达、圆角兜底 24dp、HDR 在上横屏在下、12 色时间轴、清偿 Screen 直读 AppContainer（HomeScreen/ArticleScreen 收口 VM）。Apply 阶段 38 任务全勾，双构建清零（仅 1 个 M3 internal 抑制警告经 stop5-d-build-risk-panel-suppress 接受）。QA 四轮真机反馈全部闭环；验收期用户追加输入栏把手优化（拖动振动 + 两层实心圆）并实现。STOP_6 user-verified-ok 后归档，规格 sync-now（38 条 added 写入主 spec）。

## 踩坑与回退

- **QA1 封面纯黑**：初版 pending 门「L1 未命中 → null 不发请求」挡住 Coil 盘/内存已有图 → 改首帧即给 http 模型、pending 期仅禁网。
- **QA1 冷启动崩**：后台/解锁瞬间主线程 startForegroundService 被系统杀 → catch FGS-not-allowed。
- **QA2 冷启动「变慢」证伪**：对照实验（HEAD + 同 versionCode + 同 debug 形态）证明同档；「HEAD 0.8s」是降级安装触发 MigrationDowngradeException 崩溃环的假象。教训：版本对照测量必须同 versionCode 同构建形态。
- **QA2 NI 整理「已暂停」**：真根因是设备 AI 搜索（Embedding）能力关闭 → UI 诚实显示「不可用」而非误导性 Paused。
- **QA3 封面刷新后空白**：Coil3 默认 `AsyncImageModelEqualityDelegate.Default` 不比 `networkCachePolicy`/`httpHeaders`（3.5.0 字节码确认）→ pending 放行后请求不重发 → `pendingCoverMissed` + `key(coverRequestRevision)` 重建 painter；同隐患的 Referer 重试（headers 翻转不重发）一并发掘修复。
- **QA4 自动缓存「没生效」**：三因叠加——① 冷启动撞 ColorOS HANS 后台联网防火墙 ~1s 窗口（`Destroyed live tcp sockets` → `state to fg`）network_not_allowed 无补偿；② 保活 overlay 摘除 27ms ON_STOP 闪烁误取消前台触发；③ triggerNow 持锁跑整轮 2m51s 阻塞后续触发 → 触发层/运行层分层重构（触发只入队、稳定态去抖 1s、网络受限前台 15s 补偿 ≤2 次）。
- **探索期根因被审计推翻**：bug5「导入 blanket 清缓存」、bug6「改设置不触发调度」等初判在 Phase 4 被证伪并改写——explore-notes 保留证伪记录。

## 真机与单测债务

- 真机：PMA120（手机）+ OPD2515（平板）双形态 debug/release 均装验；四轮反馈闭环证据见 retrospective 与 STOP_6.md。
- 单测：全量 3495+ 绿；新增守卫 FeedCoverCacheContractTest（painter 重建）、ArticleAutoCacheLifecyclePolicyTest（去抖/补偿/不阻塞）、FormFieldPointerSelectionGuardTest（把手振动+实心圆）。
- 已知缺口：① 构建警告 1 个（M3 internal API 抑制，用户决策 accept-risk，mem-233）；② startupGate 以首页首帧为就绪点，息屏/秒切后台会话生命周期钩子不生效（已登记为后续方向，未修）；③ HANS 防火墙对其他 hasValidatedInternet 调用点的同类影响未排查（已登记后续方向）。
- 归档校验：本 change valid；8 个历史 change 校验失败属历史债，不挡本单。

## 建议写入 memory 的候选

- Coil3 动态门控陷阱：相等委托不比 networkCachePolicy/httpHeaders，策略/请求头翻转须重建 painter（§实现陷阱 · scene=coil-dynamic-network-gating · high）
- ColorOS HANS 后台联网防火墙 ~1s 冷启动窗口；环境受限跳过须配补偿重试（§实现陷阱 · scene=coloros-hans-network-gate · high）
- 生命周期副作用用稳定态：ProcessLifecycleOwner 700ms 之外仍有 overlay 摘除 27ms 闪烁，ON_STOP 副作用去抖 ~1s 提交（§实现陷阱 · scene=lifecycle-stable-state-debounce · high）
- 调度锁不得覆盖整轮运行；触发层只入队、运行层串行补轮（§实现陷阱 · scene=scheduler-lock-no-long-run · high）
- 版本对照测量必须同 versionCode 同构建形态；降级安装触发迁移拒绝崩溃环会制造「旧版更快」假象（§测试与验证 · scene=version-compare-same-code-form · high）
- 能力关闭时 UI 状态要诚实（Unavailable），不得显示误导性 Paused（§用户强调 · scene=capability-disabled-honest-state · medium）

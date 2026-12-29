---
type: Review Report
title: Critic — v14710-foreground-power-thermal
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-07-26T17:53:00+08:00
change: v14710-foreground-power-thermal
---

## 需求挑战报告：v14710 前台热耗监控降耗

### 核心假设（需验证）

- **A1 主因归因未量化**：plan 断言「壳层玻璃静止重采」为最大 GPU 头、Boost 悬挂为高收益，但**未真机采样量化**。可能实际主因是端侧驻留热地板（不可降），或 Boost 已被某处隐式 End。挑战：无量化则「大幅度降耗」无依据，可能投入大头却收益小。
- **A2 Boost 悬挂未审计**：`NavigationPerfBooster.onNavigationStart` 非正文路径是否真无 End，仅从调用点 grep 推断；可能有 `LaunchedEffect`/`BackHandler` 隐式配对。挑战：若实际已配对，§2.1 收益为零。
- **A3 Haze/Backdrop 库能力未验证**：DirtyGate「消费者侧复用上一帧」假设库支持采样结果缓存复用；Haze（dev.chrisbanes.haze）与 Kyant Backdrop 是否暴露「用上一帧」API 未查。挑战：若不支持，A 方案落不了地，须回退 B（源侧暂停 invalidation），但 B 改动面更大、风险更高。
- **A4 release `Log.i` 保留未确认**：ProGuard/R8 配置是否保留 `android.util.Log.i` 调用未核；若被优化或 tag 不稳，release 拉不到 log。挑战：遥测在 release 静默失效则 §1 目标落空。
- **A5 心跳 30s 耗电自相矛盾**：用 `Handler.postDelayed` 每 30s 唤醒主线程打 log，本身贡献耗电；前后台切换边界未定。挑战：监控本身可能被用户感知为耗电源。
- **A6 preload「空转」判定标准缺失**：plan §2.4 说「仅修无意义重复调度」，但何为「无意义」未定义；驻留 skip unload 是用户意图，preload 是驻留效果一部分。挑战：判定过激会伤驻留（与「不削弱驻留」矛盾），过松则 §2.4 无收益。

### 缺失场景

- **S1 省电模式**：`PowerManager.isPowerSaveMode=true` 时玻璃/Boost/遥测该不该降？plan 只采集该字段，未说策略。省电模式常是发热用户主动开启的场景。
- **S2 热状态升级**：`THERMAL_STATUS_MODERATE/SEVERE` 时 DirtyGate 是否要更激进？plan 只说 LLM 侧 throttle，玻璃侧未说。热状态升级时壳层仍 live 可能加剧发热。
- **S3 旋转瞬间**：mem-105/106/112 旋转闪铁律。DirtyGate 在旋转 remount 期间状态如何？冻结帧可能被当成拉伸遮罩误用。
- **S4 浮层关闭过渡**：浮层打开时壳层强制 live（plan 已写）；但浮层**关闭瞬间**壳层从 live 回 frozen，可能闪一帧旧采样。plan 未说过渡。
- **S5 冷启动首帧**：壳层无「上一帧」可复用时 DirtyGate 初值？若默认 frozen 会首帧空白；若默认 live 则冷启动仍全采。
- **S6 多窗口/分屏**：sustainedMode 在分屏下的行为；DirtyGate 对不可见分屏窗口是否该冻结。
- **S7 推理进行中**：端侧推理时壳层 DirtyGate 是否要让路？mem-101 保护窗只让 PreVec 让路，玻璃侧未说；推理+玻璃同时跑可能双倍热。
- **S8 用户拉 log 入口**：plan 有 `pull-power-thermal-log.sh` 但 README 是否教用户拉？release 用户不知道怎么拉则遥测无价值。
- **S9 log 滚动/大小**：release 长期跑 30s 心跳，log 文件无限增长；无滚动策略可能占满存储。

### 优先级疑问

- **P1 遥测 vs 降耗谁先**：plan §0→§1→§2 顺序是 bump→遥测→降耗；但用户要「大幅度降耗」，遥测是手段。若先做遥测再降耗，用户体感慢；若先降耗再遥测，则无数据验证降耗效果。矛盾。
- **P2 §2.1 Boost 修复 vs §2.2 DirtyGate**：Boost 零视觉风险高收益，应优先；DirtyGate 高风险（A3 库能力未知）。plan 已排 §2.1 在前，但未明示「若 A3 不支持则 §2.2 整段跳过」。
- **P3 §2.3 HDR 审计 P0 理由**：idle 已停 vsync，UltraHdr 在屏持 GL 是静态；收益可能很小，是否够 P0？
- **P4 §2.4 端侧旁路「大幅度」**：不卸载驻留则热地板不动，仅修 preload 空转，体感可能不足「大幅度」。用户预期与方案上限是否匹配？

### 用户故事矛盾

- **「大幅度降耗」 vs 「不削弱驻留」**：驻留本身是热地板（NPU/GPU 域保持唤醒），不卸载则降耗上限受限；用户预期「大幅度」可能无法在不伤驻留前提下达成。须明确预期管理。
- **「不影响端侧运行和驻留效果」 vs 「防 preload 空转」**：preload 是驻留效果的一部分（预热模型）；「空转」判定若把预热也算进去，会伤驻留首任务延迟。
- **「release/debug 均可拉 log」 vs 「30s 心跳」**：release 长期跑写大量 log，用户存储与自身耗电；心跳频率与滚动策略未定。
- **「不改错 glass-on-glass 采样」 vs 「壳层 DirtyGate」**：壳层与嵌套边界可能模糊——如顶栏内含菜单按钮、底栏内含标签 chip，这些「壳层上的组件」是否算嵌套？plan 说「壳层非嵌套」但未给判定准则。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] T1 真机采样量化主因（Boost vs 玻璃 vs 驻留），给「大幅度」以依据
- [ ] T2 Haze/Backdrop 库是否支持「消费者侧复用上一帧」API — 决定 A/B 走向
- [ ] T3 省电模式/热状态升级时玻璃侧策略
- [ ] T4 旋转瞬间 DirtyGate 状态（不违反 mem-105/106/112）
- [ ] T5 浮层关闭瞬间壳层 live→frozen 过渡（不闪旧帧）
- [ ] T6 冷启动首帧 DirtyGate 初值
- [ ] T7 release ProGuard/R8 对 `Log.i` 的保留配置
- [ ] T8 preload「空转」判定标准（不伤驻留首任务延迟）
- [ ] T9 README 是否教用户拉 log + log 滚动策略
- [ ] T10 DirtyGate 与推理保护窗协同（mem-101）
- [ ] T11 壳层 vs 嵌套判定准则（顶栏内菜单按钮/底栏内 chip 算哪层）

### 记忆回归检查

| memory | 本需求是否可能再犯 | 处置 |
|---|---|---|
| mem-076/087 anr-no-degrade-visual | DirtyGate 可能被写成关 Haze/tint-only/降 blur 顶替 | `must-fix-before-propose` |
| mem-099 glass-sample-session | DirtyGate 可能误改 resolve 矩阵/合并角色 | `must-fix-before-propose` |
| mem-100 overlay-capture-stack | DirtyGate 可能误挂嵌套 chrome | `must-fix-before-propose` |
| mem-093 backdrop locals | 可能改 Local 分离 | `must-fix-before-propose` |
| mem-101 ui-performance-protect | DirtyGate 输入可协同但不得改玻璃参数；推理保护窗与 Gate 协同未定 | `must-fix-before-propose` |
| mem-059 gradient-card-chrome | 可见卡可能被改成采页源 | `must-fix-before-propose` |
| mem-117 local-hdr-main-window-sdr | HDR 审计可能擅自加 colorMode 切换 | `must-fix-before-propose` |
| mem-034 prevec-npu-contention | 端侧旁路可能改争用 Policy | `must-fix-before-propose` |
| mem-042 no-rollback-without-head | 实现期可能擅自 restore | `accept-risk`（流程性） |
| mem-056 tdd-sync | 改代码须同步改单测 | `must-fix-before-propose` |
| mem-083 upgrade-full-session-summary | README/UPGRADE 不可薄摘要 | `must-fix-before-propose` |
| mem-116 no-unauthorized-colormode-flash | HDR 审计不得擅自加黑遮罩 | `must-fix-before-propose` |
| mem-105/106/112 rotation | DirtyGate 旋转瞬间不得拉伸/freeze 延长顶闪 | `must-fix-before-propose` |
| mem-077/078/085 dialog-width/scroll | DirtyGate 不得为躲裁切改弹窗尺寸 | `must-fix-before-propose` |
| mem-081 panel-drag-keep-liquid-glass | 面板拖拽期不得降级玻璃 | `must-fix-before-propose` |

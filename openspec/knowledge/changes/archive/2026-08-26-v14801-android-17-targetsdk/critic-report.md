---
type: Review Report
title: Critic — v14801-android-17-targetsdk
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2, android-17]
timestamp: 2026-08-26T02:45:00+08:00
change: v14801-android-17-targetsdk
---

# 需求挑战报告：LightSpot 1.4.8.01 · Android 17（targetSdk 37）

## 核心假设（需验证）

- **假设：targetSdk 37 主要风险在「兼容清单」内可控** — 端侧 LLM + `largeHeap` 遇 Android 17 MemoryLimiter 的行为未在 explore 阶段用真机量化；假设不成立时可能在用户侧表现为「无故杀进程」而非可解释 OOM。
- **假设：JobScheduler 替换/并行 ArticleContentAutoCache 协程调度更优** — 未验证 ColorOS/Hans 对 JobScheduler 与现有 Inference FGS + WakeLock 组合的调度优先级；假设不成立可能自动缓存更慢或更不触发。
- **假设：PreVec AlarmManager 看门狗优于协程 delay** — 未验证 Android 17 精确闹钟权限/配额对后台预向量化是否更严；假设不成立可能 alarm 被推迟，stall 恢复反而变差。
- **假设：xHE-AAC @128kbps 听感与现 AAC 等价** — 仅逻辑推断，无 A/B 样本；设备无 xHE-AAC 时回退链可测，但有 xHE-AAC 时「同码率不同编码器」差异未验证。
- **假设：大屏适配已足够** — `CandybarPortraitLock` + `AdaptiveScaffold` 已存在，但 `UnifiedWebVideoPlayer` 全屏锁向未在 explore 中读码确认；假设不成立平板横屏全屏可能异常。

## 缺失场景

- **覆盖升级失败**：SHA-256 验收写入计划，但未定义「开发者误用 debug keystore 打 release」的 CI/脚本拦截。
- **无 Android 17 真机时的交付**：Robolectric sdk=33 无法覆盖 target 37 行为；若 QA 设备暂缺，发版门禁是否仍坚持？
- **播客后台 + 内嵌视频 pause 交互**：用户切后台时若播客正在播，内嵌视频 pause 逻辑须排除播客/全屏 VideoPlayerActivity，否则可能误停合法后台音频。
- **ECH/CT 单域失败**：network_security_config 按域兜底已计划，但未列「首批必测域名清单」（DeepSeek、火山 TTS、主要 RSS、Coil CDN）。
- **JobDebugInfo 暴露面**：Debug 设置页 dump 是否仅 debug 构建可见？release 是否完全剥离诊断 UI？
- **分支策略**：用户要求 `feature/v14801-android-17-targetsdk`，但 develop 开关前 main 是否保持干净未写入门禁。

## 优先级疑问

- **P0 targetSdk + 兼容 vs P1 Job/Alarm/xHE-AAC**：用户要求一并接入；若 Phase 5 时间紧，是否允许拆分？当前 explore 方向 A 否定拆分，但 critic 认为应明确「延期特性」的触发条件。
- **network_security_config**：对全站 HTTPS 应用，首版是否必须新建文件，还是仅当 ECH 失败时再引入（YAGNI）？
- **MemoryLimiter 观测**：仅日志是否足够，还是须在设置/Debug 展示最近 exit reason？

## 用户故事矛盾

- **侧载 release 用户（要稳定升级）** vs **接入 Android 17 新 API（Job/Alarm/xHE-AAC）**：新 API 增加变更面，与「最小风险升 37」存在张力；须用单测 + 覆盖安装验收平衡。
- **端侧 LLM 用户（要大内存常驻）** vs **系统 MemoryLimiter（要杀大户）**：Android 17 可能加剧矛盾；仅 target 37 不解决 LLM 内存策略。
- **开发者（要 JobDebugInfo 排障）** vs **用户（不要额外后台 Job）**：自动缓存 Job 频度与电量感知未定义上限。

## 待解决清单

- [ ] **stop2-d-1** MemoryLimiter：仅日志 vs 须 Phase 5 前定义真机压测通过标准
- [ ] **stop2-d-2** JobScheduler + AutoCache：单轨 Job 完全替代协程 worker，还是 Job 触发 + 协程执行？
- [ ] **stop2-d-3** 首版 network_security_config： preemptive 新建 vs ECH 失败后再加
- [ ] **stop2-d-4** xHE-AAC：是否要求 Android 17 真机生成一集播客做听感抽检（非单测）
- [ ] **stop2-d-5** 开发分支：`feature/v14801-android-17-targetsdk` 须在 Phase 5 前 checkout（用户已要求写入计划）

## 记忆回归检查

| memory | 判定 | 说明 |
|--------|------|------|
| mem-076 anr-no-degrade | **must-fix-before-propose** | 任何兼容修不得砍 Haze/形变；Propose 须列四条铁律单测为门禁 |
| mem-004 chip-margins | **must-fix-before-propose** | 大屏/WebView 锁向修禁止动冻结 dp |
| mem-043 adb-debug-package-id | **accept-risk** | QA 文档重复即可 |
| mem-098 liquid-glass asserts | **must-fix-before-propose** | 改生命周期/Manifest 后须跑相关回归 |
| mem-141 residency vs memory | **defer-to-prd** | MemoryLimiter 与 residency 冲突留 Phase 5 观测，不阻塞 propose |

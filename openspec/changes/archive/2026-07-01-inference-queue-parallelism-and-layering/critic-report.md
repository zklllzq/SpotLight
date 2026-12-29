---
type: Review Report
title: Critic — inference-queue-parallelism-and-layering
description: Phase 2 需求挑战报告(req-to-deliver)。对 explore-notes 做四维挑战,只提问题不给方案。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-06-30T23:35:00+08:00
change: inference-queue-parallelism-and-layering
---

## 需求挑战报告:推理排队系统并行与分层重构

### 核心假设(需验证)

- **假设1:双 lane 真并行后 UI 双 running 卡片并存是期望行为** — 挑战:`InferenceTaskQueueState.currentTask = runningTasks.firstOrNull()`(`InferenceTaskState.kt` L72)暗示 UI 长期假设单 running;`InferenceTaskListRows` / `InferenceTaskListScrollPolicy` 是否按单 running 布局?双 running 时卡片堆叠/滚动/进度条是否需适配?若 UI 仍按单 running 渲染,双 lane 真并行在 UI 侧仍表现为单卡片,用户感知不到并行 — 价值是否打折?
- **假设2:`taskStartedAtMap` 移到 `activeTaskIds.add` 之后不破坏其它依赖时序** — 挑战:是否有其它代码(日志、诊断、stage recorder)依赖 `taskStartedAtMap` 在 `taskStarted` 调用即写入?`traceTaskLog` / `diagnoseForegroundLeaseBlockReason` 是否读取此 map?
- **假设3:`backgroundTasksPaused` 时机调整(移到 `ensureTurnOrHeld` 之后)不影响端侧 worker 调度** — 挑战:`backgroundTasksPaused` 是否被 `DeferredBackgroundWorkResume` / `OnDeviceNpuBackgroundGate` / 其它后台调度依赖"取出即暂停"语义?移到租约后是否出现"取出→等租约→期间后台误启动"窗口?
- **假设4:依赖链机制在双 lane 真并行下语义不变** — 挑战:前序在云侧 lane running、后继在端侧 lane 时,后继因 `dependencyPhase != null` 退回 queued;但端侧 lane 空闲时 `tryGrantForegroundLease` 是否会因依赖等待态拒绝?`canGrantForegroundLeaseUnlocked`(L634)是否检查 `dependencyPhase`?若不检查,后继可能被 grant 租约但 `taskStarted` 又退回 queued,造成租约空转。
- **假设5:端云协同归云侧车道不会阻塞纯端侧** — 挑战:端云协同任务运行时占云侧 lane,纯端侧任务走端侧 lane 应可并行;但端云协同内部端侧段(如播客 TTS)是否经 `OnDeviceTaskQueue` 调度?若是,则端云协同的端侧段会与纯端侧任务竞争端侧单线程,实际并非"协同占云侧 lane + 端侧任务并行"。

### 缺失场景

- **端云协同 + 纯云端并行**:协同占云侧 lane,纯云端排队 — 符合预期;但协同内部端侧段经 `OnDeviceTaskQueue` 时,与纯端侧任务的端侧单线程竞争需明确(是否在 InferenceTaskList UI 显示为协同卡 running + 纯端侧卡 running?)。
- **后台批量任务(`isBackgroundBatch`)在双 lane 模型下的位置**:`blocksSameForegroundLane` 当前只对非后台互斥,后台批量是否可与非后台前台任务并行?重构后 `taskStarted` 同 lane 互斥判定是否对后台批量豁免?若豁免,后台批量与前台任务同 lane 并行是否符合 JNI 单线程约束?
- **取消时序**:云端任务 running + 端侧任务 running,取消其中一个时,租约释放与 `demoteNonActiveRunningTasks` 的时序;`releaseForegroundLease` 是否在 `taskCancelled` 路径正确释放?
- **依赖链前序失败/取消**:后继解除依赖后,后继 backend 若与前序不同 lane,解除后是否立即可 grant 租约?`releaseDependentsOfRemovedPredecessor` 清除 `dependencyPhase` 后,谁 kick 后继?`ForegroundWorkResumeRegistry.notifyDependentsReleased` 是否区分 lane?
- **BatchCard 模式(AI 速览/分流/画像)`durationMs` 语义**:本期不改,但 bug3 修复后 `taskStartedAtMap` 占位时机调整,是否影响 BatchCard 的 `submitBatchForegroundStats`(`InferenceTaskCoordinator.kt` L1099-1107)耗时计算?BatchCard 用 `externalCoordinatorLifecycle=true`,worker 不调 `taskStarted`,回退 `taskEnqueuedAtMap` — 此回退路径在 Phase 1.3「不再回退 enqueueAt」后是否破坏 BatchCard 历史?
- **`waitInterInferenceGapIfNeeded` 改 `updatePhase` 后的 queued 任务 phase 初始化**:若 `updatePhase` 对 queued 任务不生效,3 秒冷却期间排队卡片无"缓冲中"文案;需确认 `applyTaskPhaseUpdate` 对 queued 任务的行为。

### 优先级疑问

- **bug3 是否独立 P0?** bug3 是 bug1 副作用(端侧任务被云端阻塞等租约 → `taskStartedAtMap` 提前占位)。修复 bug1 后端侧不再等租业,`taskStartedAtMap` 占位时刻 ≈ 真正执行时刻,bug3 可能自然消失。是否仍需独立修 `taskStartedAtMap` 占位时机?理由:即使 bug1 修复,`waitInterInferenceGapIfNeeded` L417 仍会在租约前调 `taskStarted` 提前占位(3 秒冷却),且 `taskStartedAtMap.putIfAbsent` 无条件写入的设计本身有缺陷 — 独立修才能根治。但 P0 还是 P1?
- **3 层重构是否本期必须?** 用户要求「系统性、完整性、梳理整体架构」,但 coordinator 1900 行拆分风险高(mem-018 警告单场景补丁,但重构本身也有回归风险)。是否可 Phase 1 修 bug + 后续独立 change 做重构?理由:用户明确要求一次性落地,且 mem-018 反复踩坑正是没重构的代价。但需确认用户接受重构风险。
- **`queueDurationMs` 新字段是否本期必须?** 用户只明确「durationMs 不得含排队」,未要求拆分字段。新增字段涉及 DataStore schema 演进 + UI 适配,是否过度?

### 用户故事矛盾

- **「云+端并行」vs mem-017/018「统一租约避免抢执行」**:mem-017/018 强调统一 `ForegroundTaskExecutor` 租约避免抢执行感知;双 lane 真并行后两条 running 并存,是否与「避免抢执行」矛盾?— 矛盾点:mem-017/018 的「避免抢执行」指「同一时刻 UI 只有一个 running 感知」,还是「同一 lane 不抢」?若是前者,双 lane 真并行违反此记忆;需确认 mem-017/018 的原始语境是「双 lane 退化为单 lane 的 bug」还是「设计就该单 lane」。
- **「预向量化不被误暂停」vs「端侧 running 时暂停」**:开关 ON 时,端侧 running 暂停预向量化;但端侧 running + 云端 running 同时,预向量化暂停(因端侧 running)— 此为期望。但用户 bug2 描述「云端 running + 端侧排队时不应暂停」,端侧排队时不应暂停 — 与「端侧 running 时暂停」一致。需确认:端侧 running + 云端排队时,预向量化是否暂停?(按定义:端侧 running 即暂停,不管云端状态)
- **「durationMs 不含排队」(PerItem)vs「BatchCard 含整批生命周期」**:两类任务耗时语义不一致,用户历史记录中是否会困惑?是否需统一?

### 待解决清单(可写入 PRD 遗留)

> Phase 2 critic 后用户已决策,状态更新如下。

1. **[已决·must-fix]** UI 双 running 卡片展示适配 — S1 确认 UI+实际都双 running;Phase 3/5 处理 `currentTask` 单 running 假设、`InferenceTaskListRows`/`ScrollPolicy` 双 running 布局。
2. **[已决·must-fix]** BatchCard `durationMs` 回退路径 — S5 保留整批生命周期语义,Phase 1.3 给 BatchCard 留特殊回退(`externalCoordinatorLifecycle=true` 仍回退 `taskEnqueuedAtMap`)。
3. **[已决·confirm]** `waitInterInferenceGapIfNeeded` 缓冲文案 + 卡片在 running 组 — S6 保留 `taskStarted("缓冲中…N 秒")`,仅修 `taskStartedAtMap` 占位时机。
4. **[已决·must-fix]** 端云协同内部端侧段与纯端侧任务的端侧单线程竞争 — S1 已明确"端侧有且只能有一个在运行中",协同端侧段经 `OnDeviceTaskQueue` 时与纯端侧任务竞争端侧单线程,UI 按实际 running 展示(协同卡占云侧 lane,但其端侧段执行时端侧 lane 显示协同端侧段 running)。
5. **[已决·confirm]** 依赖链跨 lane 解除 — S4 解除依赖后按排队顺序入队,不跳队、不立即 grant 租约。
6. **[部分·must-fix]** `backgroundTasksPaused` 时机调整 — Phase 1.2 仍需调整(移到 `ensureTurnOrHeld` 取得租约之后),对 `DeferredBackgroundWorkResume`/`OnDeviceNpuBackgroundGate` 的影响在 Phase 5 验证。
7. **[已决·P0]** bug3 独立修 — P1 本期必须,定级 P0,独立修 `taskStartedAtMap` 占位时机。
8. **[已决·must-fix]** 3 层重构本期必须 — P2 确认。
9. **[已决·不显示]** `queueDurationMs` 字段 — P3 不显示排队字段、不持久化,`durationMs` 不含排队;去掉 plan 中的 `queueDurationMs`。
10. **[已决·accept-risk]** mem-017/018「避免抢执行」语境 — U1 确认 = 双 lane 退化的 bug,非设计就该单 lane;双 lane 真并行符合设计意图。
11. **[已决·must-fix]** 取消时序 — S3 Phase 3 立项前定方案(must-fix-before-propose)。

### 记忆回归检查

| mem | 本需求是否可能再犯 | 决策建议 |
|---|---|---|
| mem-017 foreground-task-lease(前台 AI 须经租约) | accept-risk — 双 lane 真并行仍经 `ForegroundTaskExecutor` 租约,只是按 lane 分;租约统一性保持 | accept-risk |
| mem-018 foreground-task-lease(禁单场景补丁/按 taskType 特判) | must-fix-before-propose — 需在 proposal 明确「按 lane 通用判定,不按 taskType 特判」;Phase 1.1 修复 `blocksSameForegroundLane` 按 lane 即符合 | must-fix-before-propose |
| mem-019 foreground-task-lease(测试查 logcat 时序) | accept-risk — Phase 6 验证已纳入 logcat `lease_granted`/`lease_released` 时序检查 | accept-risk |
| mem-022 ai-insight-debug-discipline(先拉 logcat,禁双入口) | accept-risk — 不动 AI 速览 pending/phase 入口,依赖链保留 `AiInsightBatchScheduler` 唯一权威 | accept-risk |
| mem-029 capability-userstop-separation | accept-risk — 不涉用户取消/能力 disable | accept-risk |
| mem-026 capability-lifecycle-batch-stop | accept-risk — 不动能力生命周期 | accept-risk |
| mem-023 ai-insight-batch-scheduler | accept-risk — 不动 batch scheduler 权威 | accept-risk |

**关键待决**:mem-017/018 的「避免抢执行」是否与双 lane 真并行矛盾 — 这是本需求的核心假设,必须在 Phase 3 立项前确认(对应待解决清单第 10 项)。

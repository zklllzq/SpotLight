---
surface: no-ui
req-deliver-change: inference-queue-parallelism-and-layering
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

推理任务排队系统当前由 `InferenceTaskCoordinator`(1900+ 行)统一承载队列状态、双 lane 租约、耗时戳记、历史写入、依赖链、ghost demote;`OnDeviceTaskQueue` 端侧 JNI 单线程串行;`LlmTaskRouter` 云端单 worker 串行;`PreVecWorkBlockers` 与 `PreVecScheduler.requestPreVectorizationExecution` 双源判定预向量化阻塞。

三个实测 bug 已代码定位:
- bug1:`blocksSameForegroundLane = !running.isBackgroundBatch` 全局互斥,双 lane 退化为单 lane。
- bug2:`PreVecScheduler` 独立 `pendingCount>0` defer + `OnDeviceTaskQueue` 取出即置 `backgroundTasksPaused=true` 后阻塞等租约。
- bug3:`taskStartedAtMap.putIfAbsent` 无条件写入 + `waitInterInferenceGapIfNeeded` 租约前调 `taskStarted` 提前占位。

约束:不动端侧 JNI/MNN native、云端 HTTP、业务推理入口签名、`AiInsightBatchScheduler` 权威、`ForegroundCapabilityLifecycle`、后台预向量化车道内部调度。依赖链机制(8 条不变量)完整保留。

## Goals / Non-Goals

**Goals:**
- 修复 bug1:云侧/端云协同至多 1 + 端侧至多 1 running,UI 与实际都双 running;同 lane 不抢,云+端可并行。
- 修复 bug2:预向量化阻塞判定单一来源 `PreVecWorkBlockers`;开关 ON 时仅端侧 running 暂停(U2 三态)。
- 修复 bug3:`taskStartedAtMap` 仅真正进 running 时写入;PerItem `durationMs` 不含排队(含 3 秒缓冲);BatchCard 保留整批生命周期语义。
- 3 层架构重构:L1 执行层 / L2 调度状态层 / L3 记录层;层级约束严格,职责单一。
- 依赖链机制完整保留,解除后按排队顺序入队(S4)。
- 缓冲 3 秒文案保留 + 卡片在 running 组(S6)。
- 双 lane 取消时序方案明确(S3)。
- 版本 bump 1.4.6.22。

**Non-Goals:**
- 端侧 JNI 多线程(MNN native 线程安全限制,保持单线程)。
- 云端 HTTP 客户端 / `CloudInferenceService` 实现。
- 业务推理入口签名变更。
- `AiInsightBatchScheduler` / `ForegroundCapabilityLifecycle` 改动。
- 后台预向量化车道内部调度(STANDARD/ENHANCEMENT 串行)。
- 排队耗时字段持久化与展示(P3 不显示)。
- 视觉 mockup 审阅(surface=no-ui)。

## Decisions

### D1:双 lane 真并行(按 lane 互斥,替换全 lane 互斥)

**决策**:`blocksSameForegroundLane` 改为按 lane 判定 — `foregroundLaneIsCloud(running.backend) == foregroundLaneIsCloud(newBackend)`(同 lane 才互斥)。`taskStarted` 的 `foregroundActuallyRunning` 判定改为只检查同 lane。

**为何**:`foregroundLeaseHolderCloud` / `foregroundLeaseHolderOnDevice` 双 lane 租约本就按云/端各 1 设计;端侧单线程 dispatcher + 云端单 worker 本就各自限 1。全 lane 互斥是退化,导致"全局只准 1 个"。按 lane 互斥恢复设计意图,符合用户 S1/U1 定义。

**替代方案**:保留全 lane 互斥 + 用优先级提升(`pickNextTaskToPromote`)缓解 — 否决,因 mem-018 警告单场景补丁,且用户明确要云+端并行。

### D2:预向量化阻塞判定单一来源

**决策**:`PreVecScheduler.requestPreVectorizationExecution` 移除独立 `pendingCount>0` defer 判定;所有阻塞判定走 `PreVecWorkBlockers`。`OnDeviceTaskQueue.updateBackgroundTasksPaused(true)` 时机移到 `ensureTurnOrHeld` 取得租约之后。`PreVecWorkBlockers.hasRunningForegroundOnDeviceTask` 按 U2 语义:端侧 running(不管云端)→ 暂停;云端 running + 端侧排队 → 不暂停。

**为何**:双源判定(`PreVecWorkBlockers` 精细 vs `PreVecScheduler` 粗粒度 pendingCount)不一致是 bug2 根因。统一到 `PreVecWorkBlockers` 消除不一致。`backgroundTasksPaused` 时机调整避免"取出即暂停"假信号(任务取出但等租约时不应触发预向量化暂停)。

**替代方案**:仅修 `PreVecScheduler` 判定对齐 `PreVecWorkBlockers` — 否决,因 `backgroundTasksPaused` 时机仍是假信号源,需一并修。

### D3:`taskStartedAtMap` 占位时机修正 + BatchCard 回退保留

**决策**:`taskStartedAtMap.putIfAbsent` 移到 `activeTaskIds.add(taskId)` 之后(真正进 running 才写);退回 queued 分支不写。保留 `waitInterInferenceGapIfNeeded` 的 `taskStarted("缓冲中…N 秒")` 调用(S6:卡片在 running 组 + 文案保留)。`finishForegroundWork` PerItem 任务 `startedAt` 仅取 `taskStartedAtMap`,不回退 `taskEnqueuedAtMap`;BatchCard(`historyMode == BatchCard` 或 `externalCoordinatorLifecycle=true`)保留回退 `taskEnqueuedAtMap`(整批生命周期语义)。

**为何**:bug3 根因是 `taskStartedAtMap` 在退回 queued 判定前无条件写入,等租约期间被提前占位。移到 `activeTaskIds.add` 后确保真正进 running 才写。BatchCard 模式 worker 不调 `taskStarted`,需保留回退路径(S5)。

**替代方案**:全部任务不回退 enqueueAt(包括 BatchCard)— 否决,因 BatchCard 语义是"整批生命周期",含排队等待是设计意图,用户 S5 明确保留。

### D4:3 层架构拆分

**决策**:
- L1 执行层:`OnDeviceInferenceExecutor`(原 `OnDeviceTaskQueue` 执行部分)、`CloudInferenceExecutor`(原 `LlmTaskRouter` cloud channel 部分)— 仅执行 block,不持状态/租约/历史。
- L2 调度状态层:`InferenceLeaseRegistry`(双 lane 租约)、`InferenceTaskStateManager`(从 `InferenceTaskCoordinator` 拆分,持 `queueState` + 状态机 + 依赖链 + ghost demote)— 不写历史、不调 L1。
- L3 记录层:`InferenceDurationTracker`(耗时戳记,仅真正 running 时写)、`InferenceHistoryRecorder`(历史写入)— 只观察 L2 事件。
- 业务层:`LlmTaskRouter` / `PreVecScheduler` / `PreVecWorkBlockers` / `ForegroundWorkResumeRegistry` 保留为 L2/3 消费者。
- `InferenceTaskCoordinator` 拆分后保留 thin delegate 一版,降低调用点改动风险。

**为何**:`InferenceTaskCoordinator` 1900+ 行职责耦合是 mem-018 反复踩坑的根因。3 层拆分使租约/状态/历史职责单一,层级约束严格(不写历史、不调 L1 等)防止再次耦合。

**替代方案**:仅抽租约层,不拆状态/历史 — 否决,因 coordinator 仍 1500+ 行,职责耦合未解,mem-018 风险仍在。

### D5:依赖链机制保留 + 解除后按排队顺序入队

**决策**:8 条依赖不变量(`enforceDependencyPredecessorOrder` / `demoteDependencyWaitingFromRunning` / `releaseDependentsOfRemovedPredecessor` / `enqueueHomeInboxDependencyChain` / `isDependencyWaiting` / `taskForceDependencyWait` / `taskStarted` 依赖退回 / 依赖等待判定)迁入 `InferenceTaskStateManager`。`ForegroundWorkResumeRegistry` 保留为独立业务层对象,依赖解除后 `notifyDependentsReleased` kick 对应 Scheduler,但**后继不立即 grant 租约**,按排队顺序等 `taskStarted` 路径 grant(S4)。

**为何**:依赖链是 AI 速览/分流/画像等业务正确性的基础,不能弱化。`taskStarted` 中依赖等待态优先于 lane 互斥判定(带 `dependencyPhase` 一律退回 queued)。解除后按排队顺序入队避免跳队破坏拓扑。

### D6:双 lane 取消时序

**决策**:`taskCancelled` 路径顺序:释放对应 lane 租约(`releaseForegroundLease`)→ `stateAfterRemoval`(从 running 移出 + `releaseDependentsOfRemovedPredecessor`)→ 该 lane 下一个排队任务在下一轮 `taskStarted` 时按同 lane 互斥判定 grant。关键不变量:租约释放必须在 `stateAfterRemoval` 之前(避免 ghost running 占租约);`demoteNonActiveRunningTasks` 不影响另一 lane 的 running 任务。

**为何**:双 lane 并行下取消其中一个时,必须确保另一 lane running 不受影响,且被取消 lane 的下一个排队任务能进场。租约先释放再移出避免 ghost 占租约。

### D7:`backgroundTasksPaused` 时机调整(实现细节,非 spec 级)

**决策**:`OnDeviceTaskQueue`(→ `OnDeviceInferenceExecutor`)第 284 行 `updateBackgroundTasksPaused(true)` 移到 `ensureTurnOrHeld` 取得租约之后;`finally` 块 `updateBackgroundTasksPaused(false)` 时机不变。`DeferredBackgroundWorkResume` / `OnDeviceNpuBackgroundGate` 若依赖"取出即暂停"语义,在 Phase 5 验证并调整。

**为何**:任务取出后等租约期间(可能因云端任务占用云 lane 而等待)不应触发预向量化暂停,因端侧任务此时尚未真正 running。

## Risks / Trade-offs

| Risk | Mitigation |
|---|---|
| 双 lane 真并行引发 UI 抢执行感知混乱(mem-017/018 语境) | mem-017/018 语境已确认 = 双 lane 退化 bug,非设计就该单 lane;UI 双 running 是期望行为;Phase 1.1 可独立回滚恢复全 lane 互斥 |
| `InferenceTaskCoordinator` 1900 行拆分调用点遗漏 | 保留 thin delegate 一版;按文件分提交;全量编译 + autotest 回归 |
| `backgroundTasksPaused` 时机调整影响 `DeferredBackgroundWorkResume`/`OnDeviceNpuBackgroundGate` | Phase 5 验证 + autotest 端侧 L4 全能力日志观察 PreVecScheduler main loop defer/resume |
| BatchCard 回退路径与 PerItem 修复边界模糊 | `historyMode == BatchCard` 或 `externalCoordinatorLifecycle=true` 显式判定;Phase 6 验证场景 10 |
| 双 lane 取消时序租约空转 | 租约释放必须在 `stateAfterRemoval` 之前;Phase 6 验证场景 9 |
| `taskStartedAtMap` 移后,3 秒缓冲阶段 `taskStarted("缓冲中…")` 进 running 时写戳记 = 缓冲开始时刻,durationMs 含 3 秒缓冲 | 用户 S6 确认 3 秒缓冲属运行耗时,符合期望 |

## Migration Plan

1. Phase 1 修三 bug(最小改动,不重构)— 可独立合入,回滚成本低。
2. Phase 2 抽 L3 记录层(`InferenceDurationTracker` / `InferenceHistoryRecorder`)— coordinator 委托,调用点不变。
3. Phase 3 抽 L2 调度状态层(`InferenceLeaseRegistry` / `InferenceTaskStateManager`)— coordinator 拆分,保留 thin delegate。
4. Phase 4 统一预向量化阻塞判定 + UI 适配。
5. 版本 bump 1.4.6.22(versionCode + versionName + CHANGELOG)。
6. README + UPGRADE 刷新。

**回滚**:Phase 1.1 回滚恢复 `blocksSameForegroundLane` 全局互斥;Phase 2/3 重构按提交回滚;thin delegate 保留期间可切回旧实现。

## Open Questions

无(Phase 2 critic 11 项待解决全部关闭,需求定义基准已确认)。

## 代码健康基线(Phase 4 · 0B health)

> 分支:main | 工具栈:Android Kotlin(无 CLAUDE.md Health Stack,auto-detect)

| Category | Tool | Score | Status | 详情 |
|---|---|---|---|---|
| Type check | `./gradlew :app:compileDebugKotlin` | 10/10 | CLEAN | BUILD SUCCESSFUL,0 errors |
| Lint | `./gradlew :app:lintDebug` | SKIPPED | — | lintDebug 耗时长(5-10min),审计基线跳过;实施期建议跑一次 |
| Tests | `./gradlew :app:testDebugUnitTest` | 7/10 | WARNING | 1549 完成,19 failed(全在 `InferenceTaskCoordinator*Test`,`NoClassDefFoundError`) |
| Dead code | — | SKIPPED | — | 无 detekt/knip 配置 |
| Shell lint | — | SKIPPED | — | 无 shellcheck |
| GBrain | — | SKIPPED | — | 未安装 |

**Composite(权重重分配后)**:typecheck 44% + test 56% = 10×0.44 + 7×0.56 = **8.3/10 · WARNING**

**Top issues**:
- 19 个 `InferenceTaskCoordinator*Test`(`InferenceTaskCoordinatorGhostRunningTest` / `InferenceTaskCoordinatorLaneCapTest` / `InferenceTaskCoordinatorRunningGroupInvariantTest`)`NoClassDefFoundError`,疑似 `InferenceTaskCoordinator` 构造或静态依赖引用 test classpath 缺失的类(Android-only 依赖泄漏到纯 JVM 单测)。→ 已加 Task 0 修复(Phase 1 前置)。
- 19 failed 中部分断言当前期望 bug1 行为(如 `taskStarted_secondOnDeviceStaysQueuedWhenLaneOccupied` 期望 device-1 排队),本 change 修 bug1 后需更新断言为双 running。→ 已并入 Task 1.1。

**3 条建议**:
1. 修 `InferenceTaskCoordinator` test classpath(NoClassDefFoundError),恢复 coordinator 单测可跑 — 本 change 重构 coordinator 的 RED 基线前提。
2. 引入 detekt 轻量配置(可选,后续 change),补 dead code 维度。
3. 实施期跑一次 `lintDebug` 建立完整 lint 基线。

## 根因与验证计划(Phase 4 · 4 investigate)

三 bug 根因(代码已定位,explore-notes 详):

- **bug1**:`InferenceTaskCoordinator.blocksSameForegroundLane = !running.isBackgroundBatch` 全局互斥 — 双 lane 租约(`foregroundLeaseHolderCloud`/`foregroundLeaseHolderOnDevice`)退化为单 lane。验证:Phase 6 场景 ① 双 running + logcat `lease_granted` 双 lane 并行。
- **bug2**:`PreVecScheduler.requestPreVectorizationExecution` 独立 `pendingCount>0` defer 判定 + `OnDeviceTaskQueue` 第 284 行 `updateBackgroundTasksPaused(true)` 在 `ensureTurnOrHeld` 前(取出即暂停假信号)。验证:Phase 6 场景 ③④⑤ U2 三态。
- **bug3**:`InferenceTaskCoordinator.taskStarted` 中 `taskStartedAtMap.putIfAbsent` 无条件写入(退回 queued 判定前)+ `OnDeviceTaskQueue.waitInterInferenceGapIfNeeded` 租约前调 `taskStarted` 提前占位。验证:Phase 6 场景 ⑥ 端侧耗时不含排队含缓冲。

**验证计划**:tasks 5.1-5.5(autotest 端侧/云侧 L4 + logcat 时序 mem-019 + 人工 10 场景 + BatchCard 回归)。

## 统一审计报告

> 分支:main | 更新:2026-06-30T23:57+08:00

### 一句话结论

plan 已充分(三 bug 根因代码定位 + 3 层架构重构方案 + 依赖链保留 + U2 三态 + BatchCard 回退 + 取消时序),health 基线发现 19 个 coordinator 测试 NoClassDefFoundError 需前置修复(已加 Task 0),修后即可实施。

### 阶段状态(表)

| 阶段 | 状态 | 说明 |
|---|---|---|
| 0A office-hours | SKIP | 问题清晰(proposal/design 完整) |
| 0B health | DONE_WITH_CONCERNS | composite 8.3/10,19 coordinator 测试 NoClassDefFoundError |
| 1 CEO | DONE | 范围合理,3 层架构对齐 mem-018 根治,alternatives 已在 STOP_2 探讨 |
| 2A design-consultation | SKIP | surface=no-ui |
| 2B plan-design-review | SKIP | surface=no-ui |
| 3 eng-review | DONE | 架构/测试/性能审计完成,关键发现:测试断言需更新 + 测试基线修复 |
| 4 investigate | DONE | 三 bug 根因代码定位 + 验证计划 |

### 你已确认的决定

- S1/U1 双 lane 真并行(云+端各 1 running)/ S2/U2 预向量化 U2 三态 / S4 依赖解除后按排队顺序入队 / S6 缓冲 3 秒文案 + running 组 / P3/U3 不展示排队耗时 / S5 BatchCard 整批生命周期回退 / S3 双 lane 取消时序 / P1+P2 本期必须 / 版本 1.4.6.22 / 3 层架构重构 / thin delegate 一版 / 依赖链 8 不变量保留。

### 待你决定

无(STOP_2 已关闭 11 项待解决;本审计新发现 Task 0 测试基线修复 + Task 1.1 断言更新为机械执行项,非决策)。

### 专业修改摘要

- tasks.md 新增 `## 0. 测试基线修复`(0.1 诊断修复 NoClassDefFoundError + 0.2 完成)。
- tasks.md Task 1.1 追加「同步更新现有测试断言」:`LaneCapTest.taskStarted_secondOnDeviceStaysQueuedWhenLaneOccupied` 等从期望 device-1 排队改为期望 cloud-1 + device-1 双 running;`RunningGroupInvariantTest.sameLane_*` 保留(同 lane 互斥正确)。
- design.md 追加 `## 代码健康基线` + `## 根因与验证计划` + `## 统一审计报告`。

### 明确不做(NOT in scope)

端侧 JNI 多线程 / 云端 HTTP 实现 / 业务推理入口签名 / `AiInsightBatchScheduler` 权威 / `ForegroundCapabilityLifecycle` / 后台预向量化车道内部调度 / 排队耗时字段持久化 / lintDebug 全量基线(实施期可选) / detekt 引入(后续 change)。

**Memory 合规:PASS**(mem-017/018/019 遵循;mem-018 反复踩坑正是本 change 根治对象;mem-022 不动 AI 速览权威;mem-023/026/029 不适用;无 override)。

**VERDICT:可实施**(前置 Task 0 测试基线修复后进入 Phase 1)。


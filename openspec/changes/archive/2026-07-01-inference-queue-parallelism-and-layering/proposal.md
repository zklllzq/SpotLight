## Why

推理任务排队系统存在三个实测 bug + 架构扁平耦合:`InferenceTaskCoordinator`(1900+ 行)把队列状态、租约、耗时戳记、历史写入、依赖链、ghost demote 揉在一起;`blocksSameForegroundLane` 全局互斥让双 lane 租约退化为单 lane(云+端无法并行);预向量化阻塞判定双源不一致导致误暂停;`taskStartedAtMap` 提前占位导致端侧历史耗时含排队等待。需一次性修复三 bug 并按 3 层架构(执行/调度状态/记录)重构,根治 mem-018 反复踩坑的「单场景补丁」问题。

## What Changes

- **bug1 并发退化修复**:移除 `blocksSameForegroundLane` 全局互斥,改为按 lane 互斥(云侧 lane / 端侧 lane 各至多 1 running);`taskStarted` 同 lane 互斥判定。运行中支持同时一个云侧/端云协同 + 一个端侧,UI 与实际推理执行都如此。
- **bug2 预向量化误暂停修复**:`PreVecScheduler.requestPreVectorizationExecution` 移除独立 `pendingCount>0` defer 判定,阻塞判定单一来源 `PreVecWorkBlockers`;`OnDeviceTaskQueue.updateBackgroundTasksPaused(true)` 时机移到 `ensureTurnOrHeld` 取得租约之后。开关 ON 时仅端侧 running 暂停预向量化(云端 running + 端侧排队不暂停)。
- **bug3 端侧耗时含排队修复**:`taskStartedAtMap.putIfAbsent` 移到 `activeTaskIds.add` 之后(真正进 running 才写);保留 `waitInterInferenceGapIfNeeded` 的 `taskStarted("缓冲中…N 秒")` 调用(卡片在 running 组 + 文案保留);`finishForegroundWork` PerItem 任务不回退 `taskEnqueuedAtMap`,BatchCard 保留回退(整批生命周期语义)。
- **3 层架构重构**:抽取 `InferenceLeaseRegistry`(双 lane 租约)、`InferenceTaskStateManager`(状态机 + 依赖链 + ghost demote,从 coordinator 拆分)、`InferenceDurationTracker`(耗时戳记)、`InferenceHistoryRecorder`(历史写入);`InferenceTaskCoordinator` 拆分后保留 thin delegate 一版降低调用点风险。
- **依赖关系机制完整保留**:`enforceDependencyPredecessorOrder` / `demoteDependencyWaitingFromRunning` / `releaseDependentsOfRemovedPredecessor` / `enqueueHomeInboxDependencyChain` / `isDependencyWaiting` / `taskForceDependencyWait` 迁入 `InferenceTaskStateManager`;`ForegroundWorkResumeRegistry` 保留为独立业务层对象;解除依赖后按排队顺序入队(不跳队、不立即 grant 租约)。
- **UI 双 running 适配**:`InferenceTaskListRows` / `InferenceTaskListScrollPolicy` 按 `runningTasks` 列表全展示(双 running 卡片并存),`currentTask` 单 running 假设保留用于"首要任务"语义。
- **取消时序方案**:双 lane 下取消其中一个任务时,租约释放 → `stateAfterRemoval` → 该 lane 下一个排队任务进场 的顺序在 design 明确。
- **版本号更新**:1.4.6.22(versionCode + versionName + CHANGELOG,授权字段见 delivery-policy)。

## Capabilities

### New Capabilities

无新建 capability。本 change 扩展既有 4 个 capability。

### Modified Capabilities

- `ai-task-orchestration`:排队/调度/租约/状态机/依赖链/耗时戳记/历史写入 — 双 lane 真并行(云+端各 1 running)、`blocksSameForegroundLane` 按 lane 互斥(替换"Unified foreground mutual exclusion"全 lane 互斥)、`taskStartedAtMap` 占位时机修正、3 层架构拆分(`InferenceLeaseRegistry` / `InferenceTaskStateManager` / `InferenceDurationTracker` / `InferenceHistoryRecorder`)、依赖链机制保留、取消时序、BatchCard 回退保留、`backgroundTasksPaused` 时机调整(移到租约获取后)。
- `inference-task-list-ui`:UI 双 running 卡片适配 — `runningTasks` 列表全展示、`InferenceTaskListRows` 双卡布局、`InferenceTaskListScrollPolicy` 双 running 滚动策略、不展示排队耗时字段。
- `pre-vectorization-runtime`:预向量化阻塞判定单一来源 — `PreVecScheduler` 移除独立 `pendingCount>0` 判定、`PreVecWorkBlockers` 按 U2 语义(端侧 running 暂停 / 云端 running + 端侧排队不暂停)。

> `on-device-mnn-inference` 不列 Modified:`backgroundTasksPaused` 时机调整与 `OnDeviceTaskQueue` 重命名均为实现细节,无 spec 级 behavior 变化;在 design.md 说明。

## Impact

- **代码**:`data/llm/InferenceTaskCoordinator.kt`(拆分)、`data/llm/OnDeviceTaskQueue.kt`、`data/llm/LlmTaskRouter.kt`、`data/llm/ForegroundTaskExecutor.kt`、`data/llm/prevec/PreVecScheduler.kt`、`data/llm/prevec/PreVecWorkBlockers.kt`、`data/llm/InferenceTaskState.kt`、`ui/screens/InferenceTaskListRows.kt`、`ui/screens/InferenceTaskListScrollPolicy.kt`;新建 `data/llm/orchestration/InferenceLeaseRegistry.kt`、`data/llm/orchestration/InferenceTaskStateManager.kt`、`data/llm/inference/InferenceDurationTracker.kt`、`data/llm/orchestration/InferenceHistoryRecorder.kt`。
- **API/依赖**:`ForegroundTaskExecutor` 注入 `InferenceLeaseRegistry` + `InferenceTaskStateManager`(对外 API 不变);`InferenceTaskRecord` 无 schema 变更(不新增 `queueDurationMs` 字段)。
- **数据**:历史记录 `durationMs` 语义变更(PerItem 不含排队,含 3 秒缓冲;BatchCard 含整批生命周期) — 旧记录不受影响(只影响新写入)。
- **版本**:versionCode/versionName → 1.4.6.22;UPGRADE 新块;README 同步。
- **测试**:autotest 端侧/云侧 L4 全能力 + 人工 10 场景 + logcat `lease_granted`/`lease_released` 时序(mem-019)。
- **不动**:端侧 JNI/MNN native、云端 HTTP 客户端 / `CloudInferenceService`、业务推理入口签名、`AiInsightBatchScheduler` 权威、`ForegroundCapabilityLifecycle`、后台预向量化车道内部调度。

## 项目记忆合规

| mem | scene | 合规说明 |
|---|---|---|
| mem-017 | foreground-task-lease | 遵循 — 前台 AI 仍经 `ForegroundTaskExecutor` 租约;租约逻辑抽入 `InferenceLeaseRegistry` 但调用入口不变;禁止业务层抢先 `taskStarted` — Phase 1.3 保留 `taskStarted("缓冲中…")` 但修 `taskStartedAtMap` 占位时机,不破坏租约统一性 |
| mem-018 | foreground-task-lease | 遵循 — 按 lane 通用判定,不按 taskType 特判;3 层重构根治「单场景补丁」反复踩坑 |
| mem-019 | foreground-task-lease(测试) | 遵循 — Phase 6 验证纳入 logcat `lease_granted`/`lease_released` 时序检查 |
| mem-022 | ai-insight-debug-discipline | 遵循 — 不动 AI 速览 pending/phase 入口,依赖链保留 `AiInsightBatchScheduler` 唯一权威 |
| mem-023 | ai-insight-batch-scheduler | 不适用 — 不动 batch scheduler 权威 |
| mem-026 | capability-lifecycle-batch-stop | 不适用 — 不动能力生命周期 |
| mem-029 | capability-userstop-separation | 不适用 — 不涉用户取消/能力 disable |

**冲突声明**:无 memory 冲突需 override;本 change 在所有 high confidence memory 边界内。

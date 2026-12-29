## Why

AI 速览 batch 在分流 handoff 后反复出现：排队→运行→回排队卡住、永久排队、或排队卡片被误删。根因是 pending 队列、skip 桶、协调器卡片与 worker 异步启动四条线缺乏单一权威，多轮补丁互相打架。

## What Changes

- 引入 `AiInsightBatchScheduler` + `AiInsightScheduleOrchestration`（Trigger / merge 纯函数 / 串行 mutex）。
- Worker **原子 claim** 私有 `workQueue`；`SupervisorJob` 在 launch 前同步置 `batchJob`。
- merge **分层**：skip 桶仅 prune `existingPending`；`listPendingInsightGenerationItems`（newPending）为权威候选。
- `TriageHandoff` 专用 handoff；`ForegroundWorkResumeProvider` 单续跑入口。
- queueEmpty 仅当 `newPending.isEmpty()` 才 dismiss；禁止 retain 死循环。
- 单测：`AiInsightScheduleOrchestrationTest` 等。
- **不修改版本字段**（本次未明示 bump）。

## Capabilities

### Modified Capabilities

- `ai-task-orchestration`: AI 速览 batch 调度、handoff、pending merge 与 worker claim 契约。

## Impact

- `AiInsightBatchScheduler.kt`, `AiInsightScheduleOrchestration.kt`（新）
- `ForegroundBatchWorkSession.kt`, `ForegroundWorkResumeProviders.kt`, `HomeForegroundPipeline.kt`
- `HomeViewModel.kt`, `InferenceTaskCoordinator.kt`, `ForegroundWorkLifecycle.kt`
